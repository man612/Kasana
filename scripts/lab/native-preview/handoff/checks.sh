#!/usr/bin/env bash
set -e
for script in scripts/design-system/{check,interaction,test_check}.py scripts/lab/native-preview/g45/check-pacing.py;do python3 -B "$script";done
for script in scripts/check-{public-identity,compose-boundaries,doc-links}.mjs;do node "$script";done
