# Purpose: Establishes the fixed Flow 21 rollout boundary before confirmation functions deploy.
# Outstanding issues: Requires Firebase Admin access to the explicitly selected project.
# AI use: GPT-6 (OpenAI), through Codex, assisted Lalith Valluru with rollout setup and tests.
"""Run once BEFORE deploying Flow 21; rerunning preserves the original feature start.

    python functions/enable_confirmation_recovery.py --project PROJECT_ID

FIRESTORE_EMULATOR_HOST routes this command to a local emulator when set.
"""
import argparse
from datetime import datetime
from google.api_core.exceptions import AlreadyExists
from google.cloud import firestore


def enable_confirmation_recovery(db):
    """Create a server-timestamp rollout boundary exactly once; never advance it."""
    config = db.document("confirmationRecovery/config")
    try:
        config.create({"startedAt": firestore.SERVER_TIMESTAMP})
    except AlreadyExists:
        pass
    started_at = (config.get().to_dict() or {}).get("startedAt")
    if not isinstance(started_at, datetime):
        raise ValueError("Existing confirmation recovery config has no valid startedAt; do not deploy until corrected")
    return started_at


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--project", required=True)
    args = parser.parse_args()
    started_at = enable_confirmation_recovery(firestore.Client(project=args.project))
    print(f"Confirmation recovery starts at {started_at.isoformat()}; existing boundary preserved on reruns.")
