"""Hermetic tests for the downloaded Bash installer entry points (no real home writes)."""
import hashlib
import io
import os
import pathlib
import stat
import subprocess
import sys
import tarfile
import tempfile
import unittest


SCRIPTS = pathlib.Path(__file__).resolve().parent
MANAGED = '# rtok-script-installer'


@unittest.skipUnless(os.name == "posix", "Bash installer tests require a native POSIX Python and shell")
class PosixInstallerTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix='rtok-installer-test-')
        self.addCleanup(self.tmp.cleanup)
        self.root = pathlib.Path(self.tmp.name)
        self.home = self.root / 'home with spaces'
        self.home.mkdir()
        self.tools = self.root / 'tools'
        self.tools.mkdir()
        self.release = self.root / 'release'
        self.release.mkdir()
        self.target = 'linuxX64'
        self.tag = 'v0.20.1'
        self.prefix = self.home / '.local/share/rtok'
        self.bin = self.prefix / 'bin/rtok'
        self.marker = self.prefix / '.script-install-v1'
        self.env = {
            'HOME': str(self.home), 'SHELL': '/bin/bash',
            'PATH': str(self.tools) + os.pathsep + '/usr/bin:/bin',
            'RTOK_FIXTURE': str(self.release), 'RTOK_TEST_OS': 'Linux',
            'RTOK_TEST_ARCH': 'x86_64', 'TMPDIR': str(self.root),
            'LANG': 'C', 'LC_ALL': 'C',
        }
        self.make_tool('uname', '#!/bin/sh\ncase "$1" in -s) echo "$RTOK_TEST_OS";; -m) echo "$RTOK_TEST_ARCH";; esac\n')
        self.make_tool('curl', f'''#!{sys.executable}
import os, pathlib, shutil, sys
args = sys.argv[1:]
release = pathlib.Path(os.environ['RTOK_FIXTURE'])
url = args[-1]
base = 'https://github.com/pyrlyn/rtok'
if url == base + '/releases/latest':
    print((release / 'latest-url').read_text(), end='')
    sys.exit(0)
if not url.startswith(base + '/releases/download/'):
    sys.exit(3)
asset = release / url.split('/')[-1]
if not asset.is_file():
    sys.exit(22)
shutil.copyfile(asset, args[args.index('--output') + 1])
''')
        self.binary = bytes.fromhex('7f454c46020101' + '00' * 11 + '3e00') + b'\0' * 60
        self.package()

    def make_tool(self, name, script):
        f = self.tools / name
        f.write_text(script)
        f.chmod(f.stat().st_mode | stat.S_IXUSR)

    def package(self, *, tag=None, target=None, data=None, bad_hash=False, duplicate=False, symlink=False):
        self.tag = tag or self.tag
        self.target = target or self.target
        self.binary = data if data is not None else self.binary
        name = f'rtok-{self.tag}-{self.target}'
        archive = self.release / f'{name}.tar.gz'
        with tarfile.open(archive, 'w:gz') as tar:
            entry = tarfile.TarInfo(name + '/rtok')
            if symlink:
                entry.type = tarfile.SYMTYPE
                entry.linkname = '/tmp/not-allowed'
                tar.addfile(entry)
            else:
                entry.size = len(self.binary)
                entry.mode = 0o755
                tar.addfile(entry, io.BytesIO(self.binary))
                if duplicate:
                    tar.addfile(entry, io.BytesIO(self.binary))
            # Deliberately include dangerous-looking unrelated content: never extract it.
            other = tarfile.TarInfo('../../not-allowed')
            other.size = 3
            tar.addfile(other, io.BytesIO(b'bad'))
        digest = '0' * 64 if bad_hash else hashlib.sha256(archive.read_bytes()).hexdigest()
        (self.release / 'SHA256SUMS').write_text(f'{digest}  {archive.name}\n')
        (self.release / 'latest-url').write_text(f'https://github.com/pyrlyn/rtok/releases/tag/{self.tag}')

    def launch(self, action, *args, success=True):
        # This is the same stdin entry point as `curl ... | bash`.
        result = subprocess.run(['bash', '-s', '--', *args], input=(SCRIPTS / f'{action}.sh').read_bytes(),
                                capture_output=True, env=self.env, cwd=self.root, timeout=15)
        if success:
            self.assertEqual(result.returncode, 0, result.stderr.decode())
        else:
            self.assertNotEqual(result.returncode, 0, result.stdout.decode())
        return result

    def assert_no_install(self):
        self.assertFalse(self.bin.exists())
        self.assertFalse(self.marker.exists())
        self.assertFalse((self.home / '.bashrc').exists())

    def test_linux_install_update_uninstall_and_preserve_data(self):
        original = '# user shell settings\nexport FOO=bar\n'
        rc = self.home / '.bashrc'
        rc.write_text(original)
        data = self.home / '.rtok'
        data.mkdir()
        (data / 'config.toml').write_text('keep me')
        self.launch('install')
        self.assertEqual(self.bin.read_bytes(), self.binary)
        self.assertTrue(self.bin.stat().st_mode & stat.S_IXUSR)
        self.assertEqual(rc.read_text().count(MANAGED), 1)
        self.assertFalse((self.root / 'not-allowed').exists())
        self.launch('install')
        self.assertEqual(rc.read_text().count(MANAGED), 1)
        self.package(tag='v0.21.0', data=self.binary + b'updated')
        self.launch('install', '--yes')
        self.assertEqual(self.bin.read_bytes(), self.binary)
        self.assertEqual(rc.read_text().count(MANAGED), 1)
        # A different file in the install parent is not script-owned.
        keep = self.prefix / 'unrelated.txt'
        keep.write_text('outside binary')
        self.launch('uninstall')
        self.assertFalse(self.bin.exists())
        self.assertFalse(self.marker.exists())
        self.assertEqual(rc.read_text(), original)
        self.assertEqual((data / 'config.toml').read_text(), 'keep me')
        self.assertEqual(keep.read_text(), 'outside binary')
        self.assertEqual(self.launch('uninstall').stdout.decode(), 'program not found\n')

    def test_mac_target_and_zsh_startup(self):
        self.env.update(RTOK_TEST_OS='Darwin', RTOK_TEST_ARCH='arm64', SHELL='/bin/zsh')
        self.package(target='macosArm64', data=bytes.fromhex('cffaedfe0c000001') + b'\0' * 64)
        self.launch('install')
        self.assertEqual(self.bin.read_bytes(), self.binary)
        self.assertIn(MANAGED, (self.home / '.zshrc').read_text())
        self.launch('uninstall')
        self.assertNotIn(MANAGED, (self.home / '.zshrc').read_text())

    def test_fish_startup(self):
        self.env['SHELL'] = '/usr/bin/fish'
        self.launch('install')
        f = self.home / '.config/fish/conf.d/rtok-script-installer.fish'
        self.assertIn(MANAGED, f.read_text())
        self.launch('uninstall')
        self.assertFalse(f.exists())

    def test_bad_digest_does_not_change_home(self):
        self.package(bad_hash=True)
        self.launch('install', success=False)
        self.assert_no_install()

    def test_duplicate_archive_member(self):
        self.package(duplicate=True)
        self.launch('install', success=False)
        self.assert_no_install()

    def test_symlink_archive_member(self):
        self.package(symlink=True)
        self.launch('install', success=False)
        self.assert_no_install()

    def test_wrong_architecture(self):
        self.package(data=b'not ELF')
        self.launch('install', success=False)
        self.assert_no_install()

    def test_unsupported_platform(self):
        self.env.update(RTOK_TEST_OS='Darwin', RTOK_TEST_ARCH='x86_64')
        self.launch('install', success=False)
        self.assert_no_install()

    def test_untrusted_latest_url(self):
        (self.release / 'latest-url').write_text('https://example.test/releases/tag/v0.21.0')
        self.launch('install', success=False)
        self.assert_no_install()

    def test_prerelease_is_rejected(self):
        (self.release / 'latest-url').write_text('https://github.com/pyrlyn/rtok/releases/tag/v0.21.0-alpha.1')
        self.launch('install', success=False)
        self.assert_no_install()

    def test_other_manager_is_not_overwritten(self):
        self.make_tool('rtok', '#!/bin/sh\necho package-managed\n')
        self.launch('install', success=False)
        self.assert_no_install()
        self.assertTrue((self.tools / 'rtok').exists())
        self.assertEqual(self.launch('uninstall').stdout.decode(), 'program not found\n')
        self.assertTrue((self.tools / 'rtok').exists())

    def test_modified_owned_binary_refuses_update_and_uninstall(self):
        self.launch('install')
        self.bin.write_bytes(b'user replaced binary')
        self.package(tag='v0.21.0')
        self.launch('install', '--yes', success=False)
        self.launch('uninstall', success=False)
        self.assertEqual(self.bin.read_bytes(), b'user replaced binary')
        self.assertTrue(self.marker.exists())
        self.assertIn(MANAGED, (self.home / '.bashrc').read_text())

    def test_failed_update_preserves_previous_binary_and_path(self):
        self.launch('install')
        old = self.bin.read_bytes()
        marker = self.marker.read_bytes()
        rc = (self.home / '.bashrc').read_bytes()
        self.package(tag='v0.21.0', bad_hash=True)
        self.launch('install', '--yes', success=False)
        self.assertEqual(self.bin.read_bytes(), old)
        self.assertEqual(self.marker.read_bytes(), marker)
        self.assertEqual((self.home / '.bashrc').read_bytes(), rc)

    def test_unowned_binary_never_removed_or_replaced(self):
        self.bin.parent.mkdir(parents=True)
        self.bin.write_bytes(b'unowned')
        self.launch('install', success=False)
        self.launch('uninstall', success=False)
        self.assertEqual(self.bin.read_bytes(), b'unowned')

    def test_rc_symlink_is_not_modified(self):
        linked = self.root / 'managed-dotfile'
        linked.write_text('# preserve symlink target\n')
        (self.home / '.bashrc').symlink_to(linked)
        self.launch('install')
        self.assertEqual(linked.read_text(), '# preserve symlink target\n')
        self.launch('uninstall')
        self.assertEqual(linked.read_text(), '# preserve symlink target\n')


if __name__ == '__main__':
    unittest.main()
