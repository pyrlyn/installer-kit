package ci

import shared "github.com/pyrlyn/ci/steps"

// Manual stage only, never on pushes, tags, PRs, or release events.
_stageIf: "${{ github.event_name == 'workflow_dispatch' && github.repository == 'pyrlyn/installer-kit' && github.ref == 'refs/heads/main' && github.run_attempt == '1' }}"
_stageIdentityEnv: {
	APPROVED_SOURCE_SHA: "${{ inputs.source_sha }}"
	STAGE_APPROVAL: "${{ inputs.approval }}"
}
_stageIdentity: {
	name: "Verify exact reviewed checkout"
	env: _stageIdentityEnv
	run: """
		set -euo pipefail
		test "$GITHUB_REPOSITORY" = pyrlyn/installer-kit
		test "$GITHUB_EVENT_NAME" = workflow_dispatch
		test "$GITHUB_REF" = refs/heads/main
		test "$GITHUB_RUN_ATTEMPT" = 1
		test "$STAGE_APPROVAL" = 'stage-only io.github.pyrlyn:installer-kit:0.1.0'
		[[ "$APPROVED_SOURCE_SHA" =~ ^[0-9a-f]{40}$ ]]
		test "$APPROVED_SOURCE_SHA" = "$GITHUB_SHA"
		test "$(git rev-parse HEAD)" = "$GITHUB_SHA"
		test "$(git ls-remote --exit-code https://github.com/pyrlyn/installer-kit.git refs/heads/main | cut -f1)" = "$GITHUB_SHA"
		test -z "$(git status --porcelain)"
		test "$(grep '^GROUP=' gradle.properties)" = GROUP=io.github.pyrlyn
		test "$(grep '^POM_ARTIFACT_ID=' gradle.properties)" = POM_ARTIFACT_ID=installer-kit
		test "$(grep '^VERSION_NAME=' gradle.properties)" = VERSION_NAME=0.1.0
		"""
}
_stageCheck: {
	name: "Require exact current-main native CI before staging"
	env: _stageIdentityEnv & {STAGE_GITHUB_TOKEN: "${{ github.token }}"}
	run: "python3 -B scripts/check-stage-preflight.py"
}
workflows: "stage-central": {
	name: "stage installer kit to maven central"
	on: workflow_dispatch: inputs: {
		source_sha: {description: "Exact reviewed current main commit (40 lowercase hexadecimal characters)", type: "string", required: true}
		approval: {description: "Confirm stage-only io.github.pyrlyn:installer-kit:0.1.0 (no public release)", type: "string", required: true}
	}
	// Deny workflow-default access; grant only the named job read scopes.
	permissions: {}
	concurrency: {group: "stage-installer-kit-0.1.0", "cancel-in-progress": false}
	jobs: {
		preflight: {
			permissions: {contents: "read", actions: "read"}
			if: _stageIf
			"runs-on": "ubuntu-24.04"
			"timeout-minutes": 5
			steps: [_checkout, _stageIdentity, _stageCheck]
		}
		stage: {
			permissions: {contents: "read", actions: "read"}
			if: _stageIf
			needs: ["preflight"]
			"runs-on": "ubuntu-24.04"
			"timeout-minutes": 30
			steps: [
				_checkout, _stageIdentity, _stageCheck, _mise,
				{
					name: "Build unsigned archives and verify exact legal metadata"
					run: "mise exec -- gradle --no-daemon --no-configuration-cache --no-build-cache check"
				},
				{
					name: "Recheck current main before using staging credentials"
					run: """
						set -euo pipefail
						test "$(git rev-parse HEAD)" = "$GITHUB_SHA"
						test "$(git ls-remote --exit-code https://github.com/pyrlyn/installer-kit.git refs/heads/main | cut -f1)" = "$GITHUB_SHA"
						test -z "$(git status --porcelain)"
						"""
				},
				// Repeat the same read-only native CI gate immediately before the
				// sole step receiving staging/signing credentials.
				_stageCheck,
				{
					name: "Sign and upload USER_MANAGED deployment only"
					env: {
						ORG_GRADLE_PROJECT_mavenCentralUsername: "${{ secrets.SONA_USERNAME }}"
						ORG_GRADLE_PROJECT_mavenCentralPassword: "${{ secrets.SONA_PASSWORD }}"
						ORG_GRADLE_PROJECT_signingInMemoryKey: "${{ secrets.SONA_GPG_KEY }}"
						ORG_GRADLE_PROJECT_signingInMemoryKeyPassword: "${{ secrets.SONA_GPG_PASSPHRASE }}"
					}
					run: """
						set -euo pipefail
						test -n "$ORG_GRADLE_PROJECT_mavenCentralUsername"
						test -n "$ORG_GRADLE_PROJECT_mavenCentralPassword"
						test -n "$ORG_GRADLE_PROJECT_signingInMemoryKey"
						test -n "$ORG_GRADLE_PROJECT_signingInMemoryKeyPassword"
						manifest_hash="$(sha256sum build/publication-proof/sha256sums | cut -d' ' -f1)"
						[[ "$manifest_hash" =~ ^[0-9a-f]{64}$ ]]
						mise exec -- gradle --no-daemon --no-configuration-cache --no-build-cache -PinstallerKitPublicationApproved=true -PsignAllPublications=true -PmavenCentralAutomaticPublishing=false -PSONATYPE_AUTOMATIC_RELEASE=false "-PinstallerKitExpectedManifestSha256=$manifest_hash" publishToMavenCentral
						"""
				},
				{
					name: "Bind unsigned publication hashes to exact source and workflow run"
					run: """
						set -euo pipefail
						{
						  printf 'source_sha=%s\\n' "$GITHUB_SHA"
						  printf 'source_tree=%s\\n' "$(git rev-parse 'HEAD^{tree}')"
						  printf 'run_id=%s\\nrun_attempt=%s\\n' "$GITHUB_RUN_ID" "$GITHUB_RUN_ATTEMPT"
						  printf 'coordinates=io.github.pyrlyn:installer-kit:0.1.0\\noperation=USER_MANAGED-stage-only\\n'
						} > build/publication-proof/identity.txt
						"""
				},
				{
					uses: shared.#Actions.uploadArtifact.ref
					with: {
						name: "installer-kit-stage-proof-${{ github.run_id }}-${{ github.run_attempt }}"
						path: """
							build/publication-proof/sha256sums
							build/publication-proof/identity.txt
							"""
						"if-no-files-found": "error"
						"retention-days": 7
					}
				},
			]
		}
	}
}
