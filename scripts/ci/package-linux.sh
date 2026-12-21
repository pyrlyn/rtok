#!/usr/bin/env bash
# Package the same staged executable and support files used by the Linux release tarball.
set -euo pipefail
export LC_ALL=C

if [[ $# != 4 ]]; then
    echo "Usage: $0 deb|rpm|all vX.Y.Z[-alpha.N] STAGE_DIR DIST_DIR" >&2
    exit 2
fi
format=$1
tag=$2
case "$format" in deb|rpm|all) ;; *) exit 2 ;; esac
if [[ ! "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+(-[a-z0-9]+(\.[a-z0-9]+)*)?$ ]]; then
    echo "Invalid release tag: $tag" >&2
    exit 2
fi
version=${tag#v}
# Debian and RPM sort a tilde prerelease before a final release.
package_version=${version/-/\~}
stage=$(cd "$3" && pwd -P)
dist=$(cd "$4" && pwd -P)
[[ -x "$stage/rtok" && -d "$stage/plugins" && -d "$stage/skills" ]]
[[ -f "$stage/README.md" && -f "$stage/CHANGELOG.md" ]]
if ! readelf -hW "$stage/rtok" | grep -F 'Advanced Micro Devices X86-64' > /dev/null; then
    echo 'Expected a Linux x86-64 ELF executable' >&2
    exit 1
fi
if [[ "$("$stage/rtok" --version)" != "rtok $version" ]]; then
    echo "Expected staged binary version rtok $version" >&2
    exit 1
fi

work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
root="$work/payload"
mkdir -p "$root/usr/bin" "$root/usr/share/rtok" "$root/usr/share/doc/rtok"
install -m 0755 "$stage/rtok" "$root/usr/bin/rtok"
cp -a "$stage/plugins" "$stage/skills" "$root/usr/share/rtok/"
install -m 0644 "$stage/README.md" "$root/usr/share/doc/rtok/README.md"
gzip -n -9 -c "$stage/CHANGELOG.md" > "$root/usr/share/doc/rtok/changelog.gz"

smoke() {
    local unpacked=$1
    cmp "$stage/rtok" "$unpacked/usr/bin/rtok"
    [[ "$("$unpacked/usr/bin/rtok" --version)" == "rtok $version" ]]
    "$unpacked/usr/bin/rtok" --help > "$work/help"
    test -s "$work/help"
    diff -r "$stage/plugins" "$unpacked/usr/share/rtok/plugins"
    diff -r "$stage/skills" "$unpacked/usr/share/rtok/skills"
}

packages=()
if [[ "$format" != rpm ]]; then
    # Read the linked glibc floor from the actual executable rather than
    # inheriting the newer glibc version installed on the packaging runner.
    glibc=$(readelf --wide --version-info "$stage/rtok" | grep -oE 'GLIBC_[0-9]+(\.[0-9]+)+' | sort -uV | tail -n1)
    glibc=${glibc#GLIBC_}
    mkdir -p "$root/DEBIAN" "$work/deb-smoke"
    cat > "$root/DEBIAN/control" <<EOF
Package: rtok
Version: $package_version
Architecture: amd64
Section: utils
Priority: optional
Maintainer: RTOK maintainers <listepo@users.noreply.github.com>
Depends: libc6 (>= $glibc), libcrypt1, libgcc-s1, zlib1g
Homepage: https://github.com/pyrlyn/rtok
Description: Token-reduction CLI for AI coding agents
 RTOK filters tool output and exposes integrations through hooks, MCP and an API proxy.
EOF
    name="rtok-$tag-linuxX64.deb"
    dpkg-deb --root-owner-group -Zgzip --build "$root" "$work/$name"
    [[ "$(dpkg-deb -f "$work/$name" Version)" == "$package_version" ]]
    [[ "$(dpkg-deb -f "$work/$name" Architecture)" == amd64 ]]
    dpkg-deb -x "$work/$name" "$work/deb-smoke"
    smoke "$work/deb-smoke"
    packages+=("$name")
    rm -r -- "$root/DEBIAN"
fi

if [[ "$format" != deb ]]; then
    mkdir -p "$work/rpmbuild"/{BUILD,BUILDROOT,RPMS,SOURCES,SPECS,SRPMS} "$work/rpm-smoke"
    cp -a "$root" "$work/rpmbuild/SOURCES/"
    cat > "$work/rpmbuild/SPECS/rtok.spec" <<EOF
# Preserve the byte-identical, prebuilt release binary.
%global __os_install_post %{nil}
%global _build_id_links none
%global _binary_payload w6.gzdio
Name: rtok
Version: $package_version
Release: 1
Summary: Token-reduction CLI for AI coding agents
License: Unspecified
URL: https://github.com/pyrlyn/rtok
BuildArch: x86_64

%description
RTOK filters tool output and exposes integrations through hooks, MCP and an API proxy.

%install
mkdir -p "%{buildroot}"
cp -a "%{_sourcedir}/payload/." "%{buildroot}/"

%files
/usr/bin/rtok
/usr/share/rtok
%doc /usr/share/doc/rtok
EOF
    rpmbuild --define "_topdir $work/rpmbuild" -bb "$work/rpmbuild/SPECS/rtok.spec"
    rpm_file="$work/rpmbuild/RPMS/x86_64/rtok-$package_version-1.x86_64.rpm"
    [[ "$(rpm -qp --queryformat '%{VERSION} %{ARCH}' "$rpm_file")" == "$package_version x86_64" ]]
    rpm2cpio "$rpm_file" | (cd "$work/rpm-smoke" && cpio --quiet --no-absolute-filenames -idm)
    smoke "$work/rpm-smoke"
    name="rtok-$tag-linuxX64.rpm"
    mv -- "$rpm_file" "$work/$name"
    packages+=("$name")
fi

for name in "${packages[@]}"; do
    mv -- "$work/$name" "$dist/$name"
    (cd "$dist" && sha256sum "$name" > "$name.sha256")
done
