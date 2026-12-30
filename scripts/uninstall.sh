#!/usr/bin/env bash
# Remove only the RTOK executable and PATH entry installed by scripts/install.sh.
set -euo pipefail
umask 077
fail() { printf 'RTOK uninstall: %s\n' "$*" >&2; exit 1; }
sha256() {
    if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" | awk '{print $1}'
    elif command -v shasum >/dev/null 2>&1; then shasum -a 256 "$1" | awk '{print $1}'
    else fail 'sha256sum or shasum is required.'; fi
}
[[ $# == 0 ]] || fail 'Usage: uninstall.sh'
[[ ${HOME:-} == /* && $HOME != / && $HOME != *$'\n'* ]] || fail 'An absolute user HOME is required.'
prefix="$HOME/.local/share/rtok"
bin="$prefix/bin"
exe="$bin/rtok"
marker="$prefix/.script-install-v1"
for path in "$prefix" "$bin" "$exe" "$marker"; do [[ ! -L $path ]] || fail "Refusing to modify symbolic link: $path"; done
if [[ ! -e $marker ]]; then
    if [[ -e $exe ]]; then fail 'Executable is not owned by this installer; no files changed.'; fi
    printf 'program not found\n'
    exit 0
fi
[[ -f $marker && -f $exe ]] || fail 'Incomplete installation; no files changed.'
IFS=' ' read -r tag hash extra < "$marker" || fail 'Invalid installer ownership marker.'
[[ $tag =~ ^v(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})$ && $hash =~ ^[0-9a-f]{64}$ && -z ${extra:-} ]] || fail 'Invalid installer ownership marker.'
[[ $(sha256 "$exe") == "$hash" ]] || fail 'Executable no longer matches the ownership marker; no files changed.'
rm -- "$exe" "$marker"
rmdir -- "$bin" "$prefix" 2>/dev/null || true
# Remove only our exact managed line, retaining all unrelated user configuration.
managed='case ":$PATH:" in *":$HOME/.local/share/rtok/bin:"*) ;; *) export PATH="${PATH:+$PATH:}$HOME/.local/share/rtok/bin";; esac # rtok-script-installer'
for rc in "$HOME/.bashrc" "$HOME/.bash_profile" "$HOME/.bash_login" "$HOME/.profile" "$HOME/.zshrc"; do
    [[ ! -L $rc && -f $rc ]] || continue
    grep -Fqx -- "$managed" "$rc" || continue
    staged=$(mktemp "$rc.rtok.XXXXXXXX") || { printf 'Could not update %s.\n' "$rc" >&2; continue; }
    if cp -p "$rc" "$staged" && RTOK_MANAGED_LINE=$managed awk '$0 != ENVIRON["RTOK_MANAGED_LINE"]' "$rc" > "$staged" && mv -f -- "$staged" "$rc"; then :
    else rm -f -- "$staged"; printf 'Could not remove managed PATH line from %s.\n' "$rc" >&2; fi
done
config=${XDG_CONFIG_HOME:-$HOME/.config}
case "$config" in
    "$HOME"/*)
        fishfile="$config/fish/conf.d/rtok-script-installer.fish"
        fishline='contains -- "$HOME/.local/share/rtok/bin" $PATH; or set -gx PATH $PATH "$HOME/.local/share/rtok/bin" # rtok-script-installer'
        if [[ ! -L $fishfile && -f $fishfile && $(cat "$fishfile") == "$fishline" ]]; then
            rm -- "$fishfile"
        fi ;;
esac
printf 'Uninstalled RTOK %s. User data and other installations were kept.\n' "$tag"
printf 'Open a new terminal for the PATH change to take effect.\n'
