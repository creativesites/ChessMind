#!/usr/bin/env bash
# Deploys the AI coach gateway to Cloud Run. Run from your computer, from anywhere in the repository:
#   PROJECT=my-gcp-project backend/deploy.sh
# Needs: gcloud (signed in, `gcloud auth login`), a Google Cloud project with billing, and Firebase added to that project.
set -euo pipefail
: "${PROJECT:?Set PROJECT to your Google Cloud project ID}"
REGION="${REGION:-us-central1}"
SERVICE="${SERVICE:-chessmind-api}"
# "monitor" logs App Check failures instead of rejecting. Play Integrity rejects APKs installed by hand, so keep this
# until the app is installed from the Play Store.
APP_CHECK_MODE="${APP_CHECK_MODE:-monitor}"
EXPLAIN_MODELS="${EXPLAIN_MODELS:-gemini-4-hydrogen,gemini-3.5-flash-lite}"
REFLECT_MODELS="${REFLECT_MODELS:-gemini-4-neon,gemini-4-hydrogen}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
IMAGE="$REGION-docker.pkg.dev/$PROJECT/chessmind/$SERVICE:$(date +%Y%m%d-%H%M%S)"

gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com aiplatform.googleapis.com --project "$PROJECT"
gcloud artifacts repositories describe chessmind --location "$REGION" --project "$PROJECT" >/dev/null 2>&1 ||
    gcloud artifacts repositories create chessmind --repository-format docker --location "$REGION" --project "$PROJECT"
NUMBER="$(gcloud projects describe "$PROJECT" --format 'value(projectNumber)')"
gcloud iam service-accounts describe "$SERVICE@$PROJECT.iam.gserviceaccount.com" --project "$PROJECT" >/dev/null 2>&1 ||
    gcloud iam service-accounts create "$SERVICE" --project "$PROJECT"
gcloud projects add-iam-policy-binding "$PROJECT" --member "serviceAccount:$SERVICE@$PROJECT.iam.gserviceaccount.com" --role roles/aiplatform.user --condition None >/dev/null

# Only the server and the shared chess rules are uploaded.
printf '/*\n!/shared\n!/backend\n/shared/*\n!/shared/chess\n**/build\n**/.gradle\n' >"$ROOT/.gcloudignore"
trap 'rm -f "$ROOT/.gcloudignore"' EXIT
BUILD="$(mktemp)"
printf 'steps:\n- name: gcr.io/cloud-builders/docker\n  args: [build, -f, backend/Dockerfile, -t, %s, .]\nimages: [%s]\noptions: {machineType: E2_HIGHCPU_8}\n' "$IMAGE" "$IMAGE" >"$BUILD"
gcloud builds submit "$ROOT" --config "$BUILD" --project "$PROJECT"

# One instance at most: the answer cache and the daily limits live in memory. The service checks sign-in itself.
gcloud run deploy "$SERVICE" --image "$IMAGE" --project "$PROJECT" --region "$REGION" --allow-unauthenticated \
    --service-account "$SERVICE@$PROJECT.iam.gserviceaccount.com" --max-instances 1 --memory 512Mi \
    --set-env-vars "^;^FIREBASE_PROJECT_ID=$PROJECT;FIREBASE_PROJECT_NUMBER=$NUMBER;APP_CHECK_MODE=$APP_CHECK_MODE;AI_PROJECT=$PROJECT;AI_EXPLAIN_MODELS=$EXPLAIN_MODELS;AI_REFLECT_MODELS=$REFLECT_MODELS"

URL="$(gcloud run services describe "$SERVICE" --project "$PROJECT" --region "$REGION" --format 'value(status.url)')"
cat <<DONE

Deployed: $URL

To give the app the AI coach:
  1. In the Firebase console, add an Android app "app.chessmind", add your signing certificate's SHA-256, turn on
     Email/Password (and Google) sign-in, and save google-services.json to android/app/.
  2. cd android && ./gradlew :app:assembleInternal -Pchessmind.aiGatewayUrl=$URL
  3. In the app, sign in (Workshop, then Account).
DONE
