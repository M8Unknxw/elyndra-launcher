#!/usr/bin/env bash
# Ce mod exact a-t-il déjà réussi tous ses essais ? Écrit le numéro du lancement à reprendre, ou rien du tout.
# « Exact » = le dossier mod/ entier est identique, au fichier près. Au moindre doute : rien, et tout est refait.
set -uo pipefail
R="repos/$GITHUB_REPOSITORY"
ICI=$(git rev-parse "HEAD:mod") || exit 0
gh api "$R/actions/workflows/mod.yml/runs?branch=main&status=success&per_page=30" \
  --jq '.workflow_runs[] | select(.head_branch=="main" and .head_repository.full_name==.repository.full_name and (.event=="push" or .event=="workflow_dispatch")) | "\(.id) \(.head_sha)"' |
while read -r ID SHA; do
  [ "$(git rev-parse -q --verify "$SHA:mod" 2>/dev/null)" = "$ICI" ] || continue
  # les deux étapes vraiment faites et réussies dans CE lancement (pas un envoi rapide qui en reprenait un autre)
  N=$(gh api "$R/actions/runs/$ID/jobs" --jq '[.jobs[] | select((.name=="compiler" or .name=="essais") and .conclusion=="success")] | length') || continue
  [ "$N" = 2 ] || continue
  A=$(gh api "$R/actions/runs/$ID/artifacts" --jq '[.artifacts[] | select(.name=="mod" and .expired==false)] | length') || continue
  [ "$A" = 1 ] || continue
  echo "$ID"; break
done
exit 0
