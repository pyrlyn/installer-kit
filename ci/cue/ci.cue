package ci

import (
	"github.com/pyrlyn/ci/pipeline"
	shared "github.com/pyrlyn/ci/steps"
)

// Ordinary public test workflow; no packaging publication, registry, deployment or secrets.
_checkout: {
	uses: shared.#Actions.checkout.ref
	with: "persist-credentials": false
}
_mise: {
	uses: shared.#Actions.mise.ref
	with: {
		version:      "2026.12.15"
		install_args: "java gradle python"
	}
}
_render: {
	name: "Verify renderer and byte-exact fixtures"
	run:  "mise run check"
}

workflows: ci: {
	name: "ci"
	on: {
		push: branches: ["main"]
		pull_request: {
			branches: ["main"]
			types:    pipeline.#PullRequestTypes
		}
		workflow_dispatch: {}
	}
	permissions: contents: "read"
	concurrency: pipeline.#Concurrency & {#push: "ref", "cancel-in-progress": "${{ github.event_name != 'push' }}"}
	jobs: {
		config: pipeline.#Generated
		linux: {
			name:              "renderer and POSIX fixtures (Linux)"
			needs:             ["config"]
			"runs-on":         "ubuntu-24.04"
			"timeout-minutes": 20
			steps: [
				_checkout,
				_mise,
				{name: "Install test shells", run: "sudo apt-get update -q && sudo apt-get install -y -q --no-install-recommends fish zsh"},
				_render,
				{name: "Actual unsigned artifact manifest positive and negative proof", run: "mise exec -- python -B scripts/test-publication-artifacts.py"},
				{name: "Manual stage preflight contract tests (offline only)", run: "mise exec -- python -B scripts/test-stage-preflight.py"},
				{name: "Publication graph proof (offline dry-run only)", run: "mise exec -- python scripts/test-publication-guard.py"},
				{name: "Actual POSIX installers and offline PowerShell fixtures", run: "mise exec -- python scripts/test-fixtures.py build/generated-fixtures --posix --windows --require-fish"},
			]
		}
		macos: {
			name:              "renderer and POSIX fixtures (macOS)"
			needs:             ["linux"]
			"runs-on":         "macos-latest"
			"timeout-minutes": 20
			steps: [
				_checkout,
				_mise,
				_render,
				{name: "Actual macOS POSIX shell fixtures", run: "mise exec -- python scripts/test-fixtures.py build/generated-fixtures --posix"},
			]
		}
		windows: {
			name:              "renderer and native PowerShell 5.1 fixtures (Windows)"
			needs:             ["linux"]
			"runs-on":         "windows-latest"
			"timeout-minutes": 20
			steps: [
				_checkout,
				_mise,
				_render,
				{name: "Native Windows PowerShell fixtures", shell: "powershell", run: "mise exec -- python scripts/test-fixtures.py build/generated-fixtures --windows --powershell powershell.exe"},
			]
		}
		"manual-result": pipeline.#ManualResult & {needs: ["config", "linux", "macos", "windows"]}
	}
}
