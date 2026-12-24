#!/bin/bash
# say.sh <logs>: puts the lines that matter on the run's public page, where they can be read without signing in.
for log in "$@"; do [ -f "$log" ] || continue
  grep -hE "^e: |error:|FAILED|AssertionError|Exception|wrong:|Undefined symbol|^(background|screen) |ld: " "$log" | sort -u | head -40 | cut -c1-400 | sed 's/%/%25/g' | awk '{printf "%s%%0A", $0}' | sed "s/^/::error title=$log::/"; echo
  tail -25 "$log" | cut -c1-300 | sed 's/%/%25/g' | awk '{printf "%s%%0A", $0}' | sed "s/^/::error title=end of $log::/"; echo
done
grep -hoE '<failure message="[^"]*"' shared/build/test-results/*/*.xml 2>/dev/null | cut -c1-900 | sed 's/%/%25/g; s/^/::error title=Why::/'
exit 0
