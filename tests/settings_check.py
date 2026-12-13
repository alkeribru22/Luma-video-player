"""Check backup key coverage, allowed ranges and privacy boundaries."""
from pathlib import Path
import re

source = (Path(__file__).resolve().parents[1] / "app/src/main/java/dev/luma/player/Main.java").read_text()
schema = source.split('void schema(){')[1].split('boolean enabled')[0]
words = ' '.join(re.findall(r'"([^"]+)"', schema)).split()
booleans = {s for s in words if s.isalpha()}
choices = {k:int(n) for k,n in re.findall(r'(\w+):(\d+)',schema)}
checks = set(re.findall(r'option\(page,"[^"]+","(\w+)"', source))
assert checks <= booleans, checks-booleans
tested = set()
for key, default, items in re.findall(r'choice\(page,"[^"]+","(\w+)",(\d+),([^;]+)\);',source):
    if not items.startswith('"'):
        items = source.split('String[] '+items+'={')[1].split('}')[0]
    actual = len(re.findall(r'"[^"]+"',items))
    assert choices[key] == actual and int(default) < actual, (key,actual)
    tested.add(key)
assert set(choices) == tested
for private in ('hidden','recent','lastUri','title','track','lightValue','content'):
    assert private not in booleans and private not in choices
print(len(checks),'switches and',len(tested),'choice ranges checked')
