"""Read-only gate for the exact reviewed current main and successful native CI.

Only the manual staging workflow calls the fixed GitHub API. Tests use
synthetic response dictionaries, not credentials or the network.
"""
import json
import os
import re
import sys
import urllib.error
import urllib.request

REPO = "pyrlyn/installer-kit"
API = "https://api.github.com/repos/" + REPO
COORDINATE = "io.github.pyrlyn:installer-kit:0.1.0"
APPROVAL = "stage-only " + COORDINATE
EXPECTED_JOBS = {
    "Workflows match their CUE source",
    "renderer and POSIX fixtures (Linux)",
    "renderer and POSIX fixtures (macOS)",
    "renderer and native PowerShell 5.1 fixtures (Windows)",
}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def identity(env):
    sha = env.get("APPROVED_SOURCE_SHA", "")
    require(re.fullmatch(r"[0-9a-f]{40}", sha), "reviewed full source SHA required")
    require(env.get("GITHUB_SHA") == sha and
            env.get("GITHUB_REPOSITORY") == REPO and
            env.get("GITHUB_REF") == "refs/heads/main" and
            env.get("GITHUB_EVENT_NAME") == "workflow_dispatch" and
            env.get("GITHUB_RUN_ATTEMPT") == "1" and
            env.get("STAGE_APPROVAL") == APPROVAL, "manual trusted-main stage identity mismatch")
    return sha


def latest_run(data, sha):
    runs = data.get("workflow_runs", [])
    require(isinstance(runs, list) and runs and data.get("total_count") == len(runs),
            "missing or incomplete exact-head native CI history")
    require(all(isinstance(r.get("id"), int) for r in runs), "invalid native CI run ID")
    run = max(runs, key=lambda r: r["id"])
    require(run.get("head_sha") == sha and run.get("head_branch") == "main" and
            run.get("event") == "push" and run.get("path") == ".github/workflows/ci.yml" and
            run.get("repository", {}).get("full_name") == REPO and
            run.get("status") == "completed" and run.get("conclusion") == "success" and
            isinstance(run.get("run_attempt"), int) and run["run_attempt"] > 0,
            "latest exact-main native CI is not successful")
    return run["id"], run["run_attempt"]


def verify_jobs(data, run_id, sha):
    jobs = data.get("jobs", [])
    require(isinstance(jobs, list) and data.get("total_count") == len(jobs),
            "incomplete native job list")
    for name in EXPECTED_JOBS:
        matches = [j for j in jobs if j.get("name") == name]
        require(len(matches) == 1 and matches[0].get("run_id") == run_id and
                matches[0].get("head_sha") == sha and
                matches[0].get("status") == "completed" and matches[0].get("conclusion") == "success",
                "missing or unsuccessful required native job")


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise ValueError("GitHub API redirect refused")


def read_json(path, token):
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())
    request = urllib.request.Request(API + path, headers={
        "Authorization": "Bearer " + token,
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
    })
    with opener.open(request, timeout=30) as response:
        require(response.status == 200, "unexpected GitHub API status")
        data = response.read(4 * 1024 * 1024 + 1)
        require(len(data) <= 4 * 1024 * 1024, "GitHub API response too large")
        return json.loads(data)


def verify_current(sha, reader):
    def verify_ref():
        ref = reader("/git/ref/heads/main")
        require(ref.get("ref") == "refs/heads/main" and ref.get("object", {}).get("sha") == sha,
                "reviewed source is no longer current main")

    runs_path = f"/actions/workflows/ci.yml/runs?head_sha={sha}&event=push&per_page=100"
    verify_ref()
    run, attempt = latest_run(reader(runs_path), sha)
    verify_jobs(reader(f"/actions/runs/{run}/attempts/{attempt}/jobs?per_page=100"), run, sha)
    # The jobs endpoint is a snapshot of one attempt. A newer run or rerun
    # could start while the job list is being checked, or main could advance.
    # Re-read both identities; a different successful run also requires review.
    require(latest_run(reader(runs_path), sha) == (run, attempt), "native CI run or attempt changed during verification")
    verify_ref()
    return run, attempt


def main():
    try:
        sha = identity(os.environ)
        token = os.environ.pop("STAGE_GITHUB_TOKEN", "")
        require(bool(token), "read-only Actions API token unavailable")
        run, attempt = verify_current(sha, lambda path: read_json(path, token))
        print(f"Reviewed current main {sha}: native CI run {run}, attempt {attempt}, required jobs passed.")
    except (ValueError, TypeError, KeyError, AttributeError, OSError, urllib.error.URLError):
        print("Stage preflight refused: exact current source and required successful native CI could not be verified.",
              file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
