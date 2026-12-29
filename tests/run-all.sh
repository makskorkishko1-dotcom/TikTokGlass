#!/usr/bin/env sh
set -eu
here=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
sh "$here/settings/run.sh"
sh "$here/filter/run.sh"
python3 "$here/visual/run.py"
python3 "$here/check-source.py"
