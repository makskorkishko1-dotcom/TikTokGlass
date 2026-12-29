"""Static scope gates; not a Kotlin/DEX patch-engine emulator."""
from pathlib import Path
import hashlib
import itertools
import os
import subprocess
import tempfile
import re
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
src = root / "extensions/tiktokglass/src/main"
patch = root / "patches/src/main/kotlin/app/tiktokglass/patches/TikTokGlassPatch.kt"
script = patch.read_text(encoding="utf-8")
contract = (root / "patches/src/main/java/app/tiktokglass/patches/PatchContract.java").read_text()
expected = ["FeedFilter.java", "GlassSettings.java", "LocalFeedRules.java", "VisualRail.java"]
actual = sorted(f.name for f in (src / "java/app/tiktokglass/extension").glob("*.java"))
assert actual == expected
manifest = ET.parse(src / "AndroidManifest.xml").getroot()
assert manifest.tag == "manifest" and len(manifest) == 0
workflow_dir = root / ".github/workflows"
assert sorted(p.name for p in workflow_dir.glob("*") if p.is_file()) == ["build-patches.yml"]
workflow = (workflow_dir / "build-patches.yml").read_text()
for marker in ("push:", "branches: [main]", "contents: read", "github.event.repository.private == false",
               "github.event.repository.id == 1516421080", "refs/heads/main", "github.run_attempt == '1'",
               "runs-on: ubuntu-24.04", "timeout-minutes: 25", "persist-credentials: false",
               "unset GITHUB_ACTOR GITHUB_TOKEN MORPHE_SIGNING_KEY", "retention-days: 1",
               "gradle --no-daemon --no-build-cache :patches:buildAndroid",
               "path: patches/build/libs/patches-*.mpp"):
    assert marker in workflow, marker
for forbidden in ("secrets.", "contents: write", "packages: write", "pull_request:", "schedule:", "workflow_dispatch:",
                  "self-hosted", ".apk", "morphe-signing.key", "git push"):
    assert forbidden not in workflow, forbidden
# Evaluate the actual conjunction against complete synthetic combinations.
condition = re.search(r"    if: >-\n(.*?)\n    runs-on:", workflow, re.S).group(1)
terms = [t.strip() for t in condition.split("&&")]
expected_terms = [
    "github.event_name == 'push'", "github.repository == 'makskorkishko1-dotcom/TikTokGlass'",
    "github.event.repository.id == 1516421080", "github.event.repository.private == false",
    "github.ref == 'refs/heads/main'", "github.run_attempt == '1'", "github.event.deleted == false",
    "github.event.forced == false", "github.event.after == github.sha", "github.event.head_commit.id == github.sha",
    "contains(github.event.head_commit.message, '[build tiktokglass mpp 0.1.0-alpha sdk-path]')",
]
assert terms == expected_terms
marker = '[build tiktokglass mpp 0.1.0-alpha sdk-path]'
keys = ['github.event_name','github.repository','github.event.repository.id','github.event.repository.private',
        'github.ref','github.run_attempt','github.event.deleted','github.event.forced','github.event.after','github.event.head_commit.id','github.event.head_commit.message']
def literal(token, ctx):
    if token.startswith("'"): return token[1:-1]
    if token == 'false': return False
    if token == 'true': return True
    if token.isdecimal(): return int(token)
    return ctx[token]
def actual(ctx):
    for term in terms:
        if term.startswith('contains('):
            left,right=term[len('contains('):-1].split(', ')
            if literal(right,ctx).casefold() not in literal(left,ctx).casefold(): return False
        else:
            left,right=term.split(' == ')
            a,b=literal(left,ctx),literal(right,ctx)
            if isinstance(a,str) and isinstance(b,str): a,b=a.casefold(),b.casefold()
            if a != b: return False
    return True
count=0
for values in itertools.product(('push','workflow_dispatch','pull_request'),('makskorkishko1-dotcom/TikTokGlass','other/repo'),(1516421080,0),(False,True),('refs/heads/main','refs/heads/other','refs/tags/v0.1.0'),('1','2'),(False,True),(False,True),('a','b'),('a','c'),(marker,'ordinary','[build apk]','[build tiktokglass mpp 0.1.0-alpha]')):
    ctx=dict(zip(keys,values));ctx['github.sha']='a'
    expected=values==('push','makskorkishko1-dotcom/TikTokGlass',1516421080,False,'refs/heads/main','1',False,False,'a','a',marker)
    assert actual(ctx)==expected
    count+=1
print('PASS exact public explicit push proof gate:',count,'contexts')
# Exercise the exact shell resolver block against synthetic official layouts, without running sdkmanager.
resolver = workflow.split('          # Resolve only the runner',1)[1].split('          "$sdkmanager" --sdk_root=',1)[0]
resolver = '\n'.join(line[10:] for line in resolver.splitlines()[1:])
assert resolver.startswith('[[ "$sdk_root" == /*') and 'test -x "$sdkmanager"' in resolver
with tempfile.TemporaryDirectory(prefix='tiktokglass-sdk-path-') as td:
    sdk_root = Path(td) / 'sdk path'
    env = {**os.environ, 'sdk_root':str(sdk_root)}
    def selected():
        return subprocess.run(['bash','-ec',resolver+'\nprintf "%s" "$sdkmanager"'],env=env,text=True,capture_output=True)
    assert selected().returncode != 0
    version = sdk_root/'cmdline-tools'/'9.0'/'bin'/'sdkmanager';version.parent.mkdir(parents=True);version.write_text('not executed');version.chmod(0o755)
    newer = sdk_root/'cmdline-tools'/'12.0'/'bin'/'sdkmanager';newer.parent.mkdir(parents=True);newer.write_text('not executed');newer.chmod(0o755)
    result=selected();assert result.returncode==0 and result.stdout==str(newer)
    latest = sdk_root/'cmdline-tools'/'latest'/'bin'/'sdkmanager';latest.parent.mkdir(parents=True);latest.write_text('not executed');latest.chmod(0o755)
    result=selected();assert result.returncode==0 and result.stdout==str(latest)
    latest.unlink();latest.symlink_to(newer)
    result=selected();assert result.returncode==0 and result.stdout==str(newer)
    latest.unlink();outside=Path(td)/'outside'/'bin'/'sdkmanager';outside.parent.mkdir(parents=True);outside.write_text('not executed');outside.chmod(0o755)
    latest.symlink_to(outside);assert selected().returncode!=0
    latest.unlink();newer.unlink();version.unlink();assert selected().returncode!=0
    # A cmdline-tools directory symlink cannot relocate the trusted SDK subtree.
    import shutil
    shutil.rmtree(sdk_root/'cmdline-tools');(sdk_root/'cmdline-tools').symlink_to(outside.parent.parent,target_is_directory=True)
    assert selected().returncode!=0
print('PASS actual SDK resolver: latest, version fallback, within-root symlink, outside-file/directory rejection, missing; no executable called')
assert workflow.count("uses: ") == 2
assert re.search(r"actions/checkout@[0-9a-f]{40}", workflow)
assert re.search(r"actions/upload-artifact@[0-9a-f]{40}", workflow)
for name, digest in {"LICENSE":"3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986",
                     "NOTICE":"a2e77c12be14c8529e06d011127fdac2338220574e46cae79d6ffb2c0c193318"}.items():
    first = (root / name).read_bytes()
    second = (root / "patches/src/main/resources/tiktokglass" / name).read_bytes()
    assert first == second and hashlib.sha256(first).hexdigest() == digest
assert "com.zhiliaoapp.musically" in contract and "2024804020L" in contract and '"48.4.2"' in contract
assert "9041803e91bcb814b4b4399fb5c85a91640b755e5e8ba76813814bf4cf2ab5ba" in contract
assert "signers.equals(java.util.Collections.singleton(SIGNER))" in contract
for marker in ('PatchContract.exactTarget(', 'listApkEntries(prefix)', 'PatchContract.preservesReceiver(',
               'val activities = listOf(mainActivity, detailActivity)',
               'it.name == "onCreate"', 'it.name == "fetchFeedList"',
               'it.returnType == "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;"',
               'invoke(settings, "initialize"', 'invoke(rail, "install"', 'invoke(feed, "filter"',
               'resourceFile(prefix + name, false)', 'default = false'):
    assert marker in script, marker
assert script.count("method.addInstruction(") == 2 and script.count("method.replaceInstruction(") == 1
assert script.count("feedMethod.addInstruction(") == script.count("feedMethod.replaceInstruction(") == 1
assert 'listOf("LICENSE", "NOTICE")' in script
assert script.index("if (!PatchContract.exactTarget(") < script.index("activities.forEach")
for f in (src / "java").rglob("*.java"):
    text = f.read_text()
    for risk in ("import java.net", "import okhttp", "import android.webkit", "setAccessible(", "Runtime.getRuntime(",
                 "ProcessBuilder(", "android.permission.RECORD_AUDIO", "android.permission.INTERNET",
                 "setOnClickListener(", "setBackground(", "performClick("):
        assert risk not in text, (f.name,risk)
for f in root.rglob("*"):
    assert not f.is_symlink()
    if f.is_file():
        assert f.suffix.lower() not in {".apk",".apks",".aab",".mpp",".mpe",".jks",".keystore",".class",".so",".jar"}
print("PASS static source and license scope: 4 bounded runtime classes, exact hook/version gates, no permissions or binaries (not Kotlin/DEX execution).")
