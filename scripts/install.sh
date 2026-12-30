#!/usr/bin/env bash
# Install the official stable RTOK binary in a user-owned, script-managed directory.
set -euo pipefail
umask 077

fail() { printf 'RTOK install: %s\n' "$*" >&2; exit 1; }
valid_tag() { [[ $1 =~ ^v(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})$ ]]; }
sha256() {
    if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" | awk '{print $1}'
    elif command -v shasum >/dev/null 2>&1; then shasum -a 256 "$1" | awk '{print $1}'
    else fail 'sha256sum or shasum is required.'; fi
}
# Compare validated stable tags without GNU sort -V (not present on stock macOS).
newer() {
    local a b i
    IFS=. read -r -a a <<< "${1#v}"
    IFS=. read -r -a b <<< "${2#v}"
    for i in 0 1 2; do
        if (( a[i] > b[i] )); then return 0; fi
        if (( a[i] < b[i] )); then return 1; fi
    done
    return 1
}

[[ $# -le 1 && (${1:-} == '' || ${1:-} == --yes) ]] || fail 'Usage: install.sh [--yes]'
[[ ${HOME:-} == /* && $HOME != / && $HOME != *$'\n'* ]] || fail 'An absolute user HOME is required.'
case "$(uname -s):$(uname -m)" in
    Darwin:arm64) target=macosArm64 ;;
    Linux:x86_64) target=linuxX64 ;;
    *) fail 'Supported platforms are Apple Silicon macOS and x86-64 Linux.' ;;
esac
prefix="$HOME/.local/share/rtok"
bin="$prefix/bin"
exe="$bin/rtok"
marker="$prefix/.script-install-v1"
for path in "$prefix" "$bin" "$exe" "$marker"; do
    [[ ! -L $path ]] || fail "Refusing to modify symbolic link: $path"
done
old_tag=''
if [[ -e $marker || -e $exe ]]; then
    [[ -f $marker && -f $exe ]] || fail 'Unrecognized or incomplete installation; no files changed.'
    IFS=' ' read -r old_tag old_hash extra < "$marker" || fail 'Invalid installer ownership marker.'
    valid_tag "$old_tag" && [[ $old_hash =~ ^[0-9a-f]{64}$ && -z ${extra:-} ]] || fail 'Invalid installer ownership marker.'
    [[ $(sha256 "$exe") == "$old_hash" ]] || fail 'Installed executable no longer matches the ownership marker; no files changed.'
else
    found=$(command -v rtok || true)
    [[ -z $found ]] || fail "RTOK already resolves to $found; update or remove that installation with its own manager first."
fi

base=https://github.com/pyrlyn/rtok
# GitHub's /releases/latest endpoint redirects to the latest non-draft stable tag.
# Do not scrape JSON or require jq/Python on the user's machine.
curl_args=(--fail --silent --show-error --location --proto '=https' --proto-redir '=https' --connect-timeout 20 --max-time 120 --retry 2)
url=$(curl "${curl_args[@]}" --head --output /dev/null --write-out '%{url_effective}' "$base/releases/latest") || fail 'Could not discover the latest stable release.'
case "$url" in "$base/releases/tag/"*) tag=${url##*/} ;; *) fail 'Unexpected latest release URL.' ;; esac
valid_tag "$tag" && [[ $url == "$base/releases/tag/$tag" ]] || fail 'Latest release is not a supported stable version.'
if [[ -n $old_tag ]]; then
    if ! newer "$tag" "$old_tag"; then
        printf 'RTOK %s is already installed; no newer release found.\n' "$old_tag"
        exit 0
    fi
    if [[ ${1:-} != --yes ]]; then
        answer=''
        if ! { printf 'Update RTOK %s to %s? [y/N] ' "$old_tag" "$tag" >/dev/tty; IFS= read -r answer </dev/tty; } 2>/dev/null; then
            fail 'Update requires confirmation; rerun with --yes to confirm non-interactively.'
        fi
        case "$answer" in y|Y|yes|YES) ;; *) printf 'Update cancelled.\n'; exit 0 ;; esac
    fi
fi

work=$(mktemp -d "${TMPDIR:-/tmp}/rtok-install.XXXXXXXX")
staged='' staged_marker=''
cleanup() {
    [[ -z $staged ]] || rm -f -- "$staged"
    [[ -z $staged_marker ]] || rm -f -- "$staged_marker"
    rm -rf -- "$work"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
name="rtok-$tag-$target"
archive="$work/$name.tar.gz"
curl "${curl_args[@]}" --max-filesize 1048576 --output "$work/SHA256SUMS" "$base/releases/download/$tag/SHA256SUMS" || fail 'Could not download release checksums.'
expected=$(awk -v asset="$name.tar.gz" '$2 == asset || $2 == "*" asset { print $1; n++ } END { if (n != 1) exit 1 }' "$work/SHA256SUMS") || fail "No unique checksum for $name.tar.gz."
[[ $expected =~ ^[0-9a-fA-F]{64}$ ]] || fail 'Invalid release checksum.'
expected=$(printf '%s' "$expected" | tr '[:upper:]' '[:lower:]')
curl "${curl_args[@]}" --max-filesize 104857600 --output "$archive" "$base/releases/download/$tag/$name.tar.gz" || fail 'Could not download the release archive.'
[[ $(sha256 "$archive") == "$expected" ]] || fail 'Archive SHA-256 verification failed; no files changed.'
entry="$name/rtok"
# Examine exactly one expected regular-file member and stream only that member.
# Never extract archive paths, permissions, links, or bundled plugin scripts.
tar -tzf "$archive" > "$work/entries" || fail 'Invalid release archive.'
[[ $(awk -v entry="$entry" '$0 == entry {n++} END {print n+0}' "$work/entries") == 1 ]] || fail 'Archive must contain exactly one executable member.'
detail=$(tar -tvzf "$archive" "$entry") || fail 'Cannot inspect executable member.'
[[ $detail == -* && $detail != *$'\n'* ]] || fail 'Executable member is not a single regular file.'
(ulimit -f 204800; tar -xOzf "$archive" "$entry" > "$work/rtok") || fail 'Could not extract executable member.'
header=$(od -An -v -tx1 -N20 "$work/rtok" | tr -d '[:space:]')
case "$target" in
    linuxX64) [[ $header == 7f454c46020101??????????????????????3e00 ]] || fail 'Release is not an ELF x86-64 executable.' ;;
    macosArm64) [[ $header == cffaedfe0c000001* ]] || fail 'Release is not a Mach-O arm64 executable.' ;;
esac
new_hash=$(sha256 "$work/rtok")
# Recheck ownership after downloading. All persistent writes follow verification.
for path in "$prefix" "$bin" "$exe" "$marker"; do [[ ! -L $path ]] || fail "Refusing to modify symbolic link: $path"; done
if [[ -n $old_tag ]]; then
    [[ -f $marker && -f $exe && $(cat "$marker") == "$old_tag $old_hash" && $(sha256 "$exe") == "$old_hash" ]] || fail 'Installation changed while downloading; retry.'
    cp -p "$exe" "$work/previous"
else
    [[ ! -e $exe && ! -e $marker ]] || fail 'Installation changed while downloading; retry.'
fi
mkdir -p -- "$bin"
staged=$(mktemp "$bin/.rtok.XXXXXXXX")
staged_marker=$(mktemp "$prefix/.rtok-marker.XXXXXXXX")
cat "$work/rtok" > "$staged"
chmod 755 "$staged"
printf '%s %s\n' "$tag" "$new_hash" > "$staged_marker"
mv -f -- "$staged" "$exe"
staged=''
if ! mv -f -- "$staged_marker" "$marker"; then
    if [[ -n $old_tag ]]; then mv -f -- "$work/previous" "$exe"; else rm -f -- "$exe"; fi
    fail 'Could not record ownership; executable installation rolled back.'
fi
staged_marker=''

# The piped Bash process cannot change its parent shell. Add a single guarded
# managed line to the appropriate shell startup file(s) for future terminals.
# Existing PATH order is preserved (Homebrew/mise retain priority).
managed='case ":$PATH:" in *":$HOME/.local/share/rtok/bin:"*) ;; *) export PATH="${PATH:+$PATH:}$HOME/.local/share/rtok/bin";; esac # rtok-script-installer'
add_path() {
    local rc=$1
    if [[ -L $rc || (-e $rc && ! -f $rc) ]]; then
        printf 'PATH not modified: %s is not a regular file.\n' "$rc" >&2
        return
    fi
    if [[ -f $rc ]] && grep -Fqx -- "$managed" "$rc"; then return; fi
    # Add a separator only if a pre-existing file has no trailing newline.
    if [[ -s $rc && -n $(tail -c 1 "$rc") ]]; then
        if ! printf '\n' >> "$rc"; then
            printf 'Could not add PATH to %s.\n' "$rc" >&2
            return 0
        fi
    fi
    if ! printf '%s\n' "$managed" >> "$rc"; then
        printf 'Could not add PATH to %s.\n' "$rc" >&2
    fi
}
shell=${SHELL:-}
case "${shell##*/}" in
    bash)
        add_path "$HOME/.bashrc"
        if [[ -e $HOME/.bash_profile ]]; then add_path "$HOME/.bash_profile"
        elif [[ -e $HOME/.bash_login ]]; then add_path "$HOME/.bash_login"
        else add_path "$HOME/.profile"; fi ;;
    zsh)
        if [[ -n ${ZDOTDIR:-} && $ZDOTDIR != "$HOME" ]]; then
            printf 'Custom ZDOTDIR detected; configure PATH manually.\n' >&2
        else add_path "$HOME/.zshrc"; fi ;;
    sh|dash|ksh) add_path "$HOME/.profile" ;;
    fish)
        config=${XDG_CONFIG_HOME:-$HOME/.config}
        case "$config" in
            "$HOME"/*)
                conf="$config/fish/conf.d"
                fishfile="$conf/rtok-script-installer.fish"
                fishline='contains -- "$HOME/.local/share/rtok/bin" $PATH; or set -gx PATH $PATH "$HOME/.local/share/rtok/bin" # rtok-script-installer'
                if [[ ! -L $conf && ! -e $fishfile && ! -L $fishfile ]] && mkdir -p "$conf"; then
                    (set -o noclobber; printf '%s\n' "$fishline" > "$fishfile") || printf 'Could not configure fish PATH.\n' >&2
                elif [[ -f $fishfile && ! -L $fishfile && $(cat "$fishfile") == "$fishline" ]]; then :
                else printf 'Fish PATH file already exists; configure PATH manually.\n' >&2; fi ;;
            *) printf 'Custom fish config outside HOME; configure PATH manually.\n' >&2 ;;
        esac ;;
    *) printf 'Shell startup file not recognized; configure PATH manually.\n' >&2 ;;
esac
printf 'Installed RTOK %s at %s\n' "$tag" "$exe"
printf 'Open a new terminal, then run rtok --version. This terminal can use: %s\n' "$exe"
printf 'For manual shell configuration: export PATH="${PATH:+$PATH:}$HOME/.local/share/rtok/bin"\n'
