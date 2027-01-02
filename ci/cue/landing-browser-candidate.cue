// TEMPORARY, review-only screenshot capture pilot. Remove this source and generated
// workflow before merging. No privileged tokens, deployment, promotion, or release.
package ci

workflows: "landing-browser-candidate": {
  name: "landing browser baseline candidate (review only)"
  on: pull_request: types: ["opened", "synchronize", "reopened"]
  permissions: contents: "read"
  jobs: capture: {
    if: "github.event.pull_request.head.repo.full_name == github.repository && github.head_ref == 'pickme-rtok-landing-visual-qa' && github.event.pull_request.draft == true && github.base_ref == 'main' && github.event.pull_request.base.sha == '84eecd54451b42114c32eaa3165fd29e1c4484dd'"
    "runs-on": "ubuntu-24.04"
    container: image: "mcr.microsoft.com/playwright@sha256:6e4815b5ff11cda4a541946976a4d75be8ad3aa034198628327e1e251067d79e"
    defaults: run: {shell: "bash", "working-directory": "landing"}
    "timeout-minutes": 25
    steps: [
      _landingCheckout & {with: ref: "${{ github.event.pull_request.head.sha }}"},
      {name: "Trust only exact checked-out review workspace", env: {REVIEW_HEAD: "${{ github.event.pull_request.head.sha }}"}, run: #"""
        set -euo pipefail
        [[ "$REVIEW_HEAD" =~ ^[a-f0-9]{40}$ ]]
        workspace="$(realpath -e -- "$GITHUB_WORKSPACE")"
        [[ "$workspace" == "$GITHUB_WORKSPACE" && "$workspace" == /* && "$workspace" != "/" ]]
        [[ -d "$workspace/.git" && ! -L "$workspace/.git" && "$(pwd -P)" == "$workspace/landing" ]]
        git config --global --add safe.directory "$workspace"
        [[ "$(git -C "$workspace" rev-parse --show-toplevel)" == "$workspace" && "$(git -C "$workspace" rev-parse HEAD)" == "$REVIEW_HEAD" ]]
        """#},
      _landingMise,
      {name: "Install pinned landing Node", run: "mise install node@24.24.0"},
      {name: "Install locked landing dependencies", run: "mise exec node@24.24.0 -- npm ci --no-audit --no-fund"},
      {name: "Verify exact review source and browser", env: {REVIEW_HEAD: "${{ github.event.pull_request.head.sha }}"}, run: #"""
        set -euo pipefail
        [[ "$REVIEW_HEAD" =~ ^[a-f0-9]{40}$ && "$(git rev-parse HEAD)" == "$REVIEW_HEAD" ]]
        mise exec node@24.24.0 -- node -e "const {chromium}=require('playwright');require('node:fs').accessSync(chromium.executablePath());if(require('@playwright/test/package.json').version!=='1.66.1')process.exit(1)"
        mise exec node@24.24.0 -- npm test
        mise exec node@24.24.0 -- npm run test:e2e -- --list
        mise exec node@24.24.0 -- npm run test:visual -- --list
        """#},
      {name: "Capture production candidate and compare without updates", env: {SITE_URL: "https://rtok.dev", REVIEW_HEAD: "${{ github.event.pull_request.head.sha }}"}, run: #"""
        set -euo pipefail
        mkdir -p build/browser-candidate
        test ! -e test/e2e/__screenshots__
        mise exec node@24.24.0 -- npm run build
        mise exec node@24.24.0 -- ./node_modules/.bin/landing-kit manifest --dir dist --out build/browser-candidate/production-proof.json --commit "$REVIEW_HEAD"
        # Only this temporary review job can create proposed expected PNGs.
        mise exec node@24.24.0 -- ./node_modules/.bin/playwright test --grep @visual --update-snapshots=all
        mise exec node@24.24.0 -- npm run test:e2e
        mise exec node@24.24.0 -- npm run test:visual
        mise exec node@24.24.0 -- ./node_modules/.bin/landing-kit verify --dir dist --manifest build/browser-candidate/production-proof.json --commit "$REVIEW_HEAD"
        """#},
      {name: "Verify preview artifact against the same candidate without updates", env: {SITE_URL: "", REVIEW_HEAD: "${{ github.event.pull_request.head.sha }}"}, run: #"""
        set -euo pipefail
        mise exec node@24.24.0 -- npm run build
        mise exec node@24.24.0 -- ./node_modules/.bin/landing-kit manifest --dir dist --out build/browser-candidate/preview-proof.json --commit "$REVIEW_HEAD"
        mise exec node@24.24.0 -- npm run test:e2e
        mise exec node@24.24.0 -- npm run test:visual
        mise exec node@24.24.0 -- ./node_modules/.bin/landing-kit verify --dir dist --manifest build/browser-candidate/preview-proof.json --commit "$REVIEW_HEAD"
        """#},
      {name: "Check raw four-image review receipt", env: {REVIEW_HEAD: "${{ github.event.pull_request.head.sha }}"}, run: #"""
        set -euo pipefail
        prefix=test/e2e/__screenshots__/pw-1.66.1-noble-amd64-6e4815b5/linux-x64/default
        [[ "$(find test/e2e/__screenshots__ -type f | wc -l)" == 4 ]]
        for variant in desktop-light desktop-dark mobile-light mobile-dark; do
          image="$prefix/$variant/visual.spec.mjs/rtok.png"
          test -s "$image" && test -f "$image" && test ! -L "$image"
          mise exec node@24.24.0 -- node -e "const b=require('node:fs').readFileSync(process.argv[1]);if(b.subarray(0,8).toString('hex')!=='89504e470d0a1a0a'||b.readUInt32BE(16)!==Number(process.argv[2])||b.readUInt32BE(20)<844)process.exit(1)" "$image" "$(case "$variant" in desktop-*) printf 1440;; *) printf 390;; esac)"
        done
        find test/e2e/__screenshots__ -type f -print0 | sort -z | xargs -0 sha256sum > build/browser-candidate/screenshots.sha256
        printf '%s\n' "$REVIEW_HEAD" > build/browser-candidate/review-head.txt
        printf '%s\n' 'pw-1.66.1-noble-amd64-6e4815b5' > build/browser-candidate/renderer.txt
        """#},
      {name: "Upload raw proposed screenshots and proof for explicit review only", uses: "actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9", with: {
        name: "rtok-browser-candidate-${{ github.event.pull_request.head.sha }}-${{ github.run_id }}-${{ github.run_attempt }}"
        path: "landing/test/e2e/__screenshots__\nlanding/build/browser-candidate"
        "if-no-files-found": "error"
        "retention-days": 7
      }},
      {name: "Upload browser failure evidence for review only", if: "failure()", uses: "actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9", with: {
        name: "rtok-browser-failure-${{ github.event.pull_request.head.sha }}-${{ github.run_id }}-${{ github.run_attempt }}"
        path: "landing/test-results"
        "if-no-files-found": "warn"
        "retention-days": 7
      }},
    ]
  }
}
