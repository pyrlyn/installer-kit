"""Offline synthetic metadata tests; no authentication, network or Central."""
import copy
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("preflight", Path(__file__).with_name("check-stage-preflight.py"))
preflight = importlib.util.module_from_spec(spec)
spec.loader.exec_module(preflight)
SHA = "a" * 40
ENV = {"APPROVED_SOURCE_SHA": SHA, "GITHUB_SHA": SHA, "GITHUB_REPOSITORY": preflight.REPO,
       "GITHUB_REF": "refs/heads/main", "GITHUB_EVENT_NAME": "workflow_dispatch",
       "GITHUB_RUN_ATTEMPT": "1", "STAGE_APPROVAL": preflight.APPROVAL}
RUN = {"id": 42, "run_attempt": 2, "head_sha": SHA, "head_branch": "main", "event": "push",
       "path": ".github/workflows/ci.yml", "repository": {"full_name": preflight.REPO},
       "status": "completed", "conclusion": "success"}
JOBS = [{"name": name, "head_sha": SHA, "run_id": 42, "status": "completed", "conclusion": "success"}
        for name in preflight.EXPECTED_JOBS]


class PreflightTests(unittest.TestCase):
    def test_exact_identity(self):
        self.assertEqual(preflight.identity(ENV), SHA)

    def test_identity_mismatch(self):
        for key, value in (("APPROVED_SOURCE_SHA", "a"), ("GITHUB_SHA", "b" * 40),
                           ("GITHUB_REF", "refs/heads/other"), ("GITHUB_REPOSITORY", "other/repo"),
                           ("GITHUB_EVENT_NAME", "push"), ("GITHUB_RUN_ATTEMPT", "2"),
                           ("STAGE_APPROVAL", "publish")):
            with self.subTest(key=key), self.assertRaises(ValueError):
                preflight.identity({**ENV, key: value})

    def test_successful_latest_run(self):
        self.assertEqual(preflight.latest_run({"total_count": 1, "workflow_runs": [RUN]}, SHA), (42, 2))

    def test_new_failure_wins_over_old_success(self):
        for outcome in ("failure", "cancelled", "skipped", None):
            with self.subTest(outcome=outcome), self.assertRaises(ValueError):
                preflight.latest_run({"total_count": 2, "workflow_runs": [RUN, {
                    **RUN, "id": 43, "conclusion": outcome,
                }]}, SHA)

    def test_wrong_run_and_truncated_history(self):
        for key, value in (("head_sha", "b" * 40), ("run_attempt", 0), ("head_branch", "dev"),
                           ("event", "pull_request"), ("path", ".github/workflows/other.yml"),
                           ("repository", {"full_name": "other/repo"}), ("status", "in_progress")):
            with self.subTest(key=key), self.assertRaises(ValueError):
                preflight.latest_run({"total_count": 1, "workflow_runs": [{**RUN, key: value}]}, SHA)
        with self.assertRaises(ValueError):
            preflight.latest_run({"total_count": 2, "workflow_runs": [RUN]}, SHA)

    def test_required_jobs(self):
        preflight.verify_jobs({"total_count": len(JOBS), "jobs": JOBS}, 42, SHA)
        for key, value in (("head_sha", "b" * 40), ("run_id", 41), ("conclusion", "skipped"),
                           ("status", "in_progress"), ("name", "other")):
            changed = copy.deepcopy(JOBS)
            changed[0][key] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                preflight.verify_jobs({"total_count": len(changed), "jobs": changed}, 42, SHA)
        for changed in (JOBS[:-1], JOBS + [JOBS[0]]):
            with self.assertRaises(ValueError):
                preflight.verify_jobs({"total_count": len(changed), "jobs": changed}, 42, SHA)

    def fake_reader(self, final_run=RUN, final_sha=SHA):
        runs_path = f"/actions/workflows/ci.yml/runs?head_sha={SHA}&event=push&per_page=100"
        jobs_path = "/actions/runs/42/attempts/2/jobs?per_page=100"
        ref_path = "/git/ref/heads/main"
        responses = [
            (ref_path, {"ref": "refs/heads/main", "object": {"sha": SHA}}),
            (runs_path, {"total_count": 1, "workflow_runs": [RUN]}),
            (jobs_path, {"total_count": len(JOBS), "jobs": JOBS}),
            (runs_path, {"total_count": 1, "workflow_runs": [final_run]}),
            (ref_path, {"ref": "refs/heads/main", "object": {"sha": final_sha}}),
        ]

        def read(path):
            expected, value = responses.pop(0)
            self.assertEqual(path, expected)
            return value

        return read, responses

    def test_stable_current_run_attempt_and_main(self):
        reader, remaining = self.fake_reader()
        self.assertEqual(preflight.verify_current(SHA, reader), (42, 2))
        self.assertFalse(remaining)

    def test_ci_changes_during_job_check(self):
        for change in ({"id": 43}, {"run_attempt": 3},
                       {"status": "queued", "conclusion": None},
                       {"status": "in_progress", "conclusion": None},
                       {"conclusion": "failure"}, {"conclusion": "cancelled"}):
            with self.subTest(change=change), self.assertRaises(ValueError):
                reader, _ = self.fake_reader(final_run={**RUN, **change})
                preflight.verify_current(SHA, reader)

    def test_main_advances_during_job_check(self):
        reader, remaining = self.fake_reader(final_sha="b" * 40)
        with self.assertRaises(ValueError):
            preflight.verify_current(SHA, reader)
        self.assertFalse(remaining)


if __name__ == "__main__":
    unittest.main()
