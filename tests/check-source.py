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
    "contains(github.event.head_commit.message, '[build tiktokglass mpp 0.1.0-alpha java11]')",
]
assert terms == expected_terms
marker = '[build tiktokglass mpp 0.1.0-alpha java11]'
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
for values in itertools.product(('push','workflow_dispatch','pull_request'),('makskorkishko1-dotcom/TikTokGlass','other/repo'),(1516421080,0),(False,True),('refs/heads/main','refs/heads/other','refs/tags/v0.1.0'),('1','2'),(False,True),(False,True),('a','b'),('a','c'),(marker,'ordinary','[build apk]','[build tiktokglass mpp 0.1.0-alpha]','[build tiktokglass mpp 0.1.0-alpha sdk-path]','[build tiktokglass mpp 0.1.0-alpha api37-package]')):
    ctx=dict(zip(keys,values));ctx['github.sha']='a'
    expected=values==('push','makskorkishko1-dotcom/TikTokGlass',1516421080,False,'refs/heads/main','1',False,False,'a','a',marker)
    assert actual(ctx)==expected
    count+=1
print('PASS exact public explicit push proof gate:',count,'contexts')
# Exercise the exact shell resolver block against synthetic official layouts, without running sdkmanager.
resolver = workflow.split('          # Resolve only the runner',1)[1].split('          # Exact stable SDK repository2-3.xml',1)[0]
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
# Execute the actual stable-list and source.properties gates without installing a package.
list_gate=workflow.split('          # Require both exact package rows before attempting installation.\n',1)[1].split('          "$sdkmanager" --sdk_root=',1)[0]
list_gate='\n'.join(line[10:] for line in list_gate.splitlines())
props_gate=workflow.split('          # Verify the exact stable base SDK, not API 37 preview or another minor release.\n',1)[1].split('          expected=',1)[0]
props_gate='\n'.join(line[10:] for line in props_gate.splitlines())
assert 'platforms;android-37.0' in workflow and "--channel=0 'platforms;android-37.0' 'build-tools;36.0.0'" in workflow
assert 'compileSdk = 36' not in (root/'extensions/tiktokglass/build.gradle.kts').read_text()
assert 'id("software.morphe.patches") version "2.3.1"' in (root/'settings.gradle.kts').read_text()
# Java contract target exactly matches the pinned Morphe plugin JVM11 Kotlin target.
patch_gradle=(root/'patches/build.gradle.kts').read_text()
assert patch_gradle.count('sourceCompatibility = JavaVersion.VERSION_11')==1
assert patch_gradle.count('targetCompatibility = JavaVersion.VERSION_11')==1
assert patch_gradle.count('options.release.set(11)')==1
assert 'tasks.withType<JavaCompile>().configureEach' in patch_gradle
assert 'compile -encoding UTF-8 --release 11' in (root/'tests/settings/run.sh').read_text()
assert 'JavaVersion.VERSION_17' in (root/'extensions/tiktokglass/build.gradle.kts').read_text()
with tempfile.TemporaryDirectory(prefix='tiktokglass-stable-sdk-fixture-') as td:
    base=Path(td);sdk=base/'sdk';listing=base/'tg-stable-sdk-list.txt';env={**os.environ,'RUNNER_TEMP':str(base),'sdk_root':str(sdk)}
    def safe(block): return subprocess.run(['bash','-ec',block],env=env,capture_output=True,text=True).returncode==0
    tools='  build-tools;36.0.0 | 36.0.0 | SDK Build Tools |\n'
    exact='  platforms;android-37.0 | 2 | Android SDK Platform 37.0 |\n'
    listing.write_text(exact+tools);assert safe(list_gate)
    for bad in ('platforms;android-37','platforms;android-37.1','platforms;android-37.0-beta1','platforms;android-36'):
        listing.write_text(exact.replace('platforms;android-37.0',bad)+tools);assert not safe(list_gate)
    listing.write_text(exact);assert not safe(list_gate)
    platform=sdk/'platforms/android-37.0';platform.mkdir(parents=True);(platform/'android.jar').write_bytes(b'synthetic nonempty jar fixture only')
    props=platform/'source.properties';good='Pkg.Revision=2\nAndroidVersion.ApiLevel=37.0\nAndroidVersion.IsBaseSdk=true\nAndroidVersion.PreviewSdkInt=0\nAndroidVersion.CodeName=\n';props.write_text(good)
    build_tools=sdk/'build-tools/36.0.0';build_tools.mkdir(parents=True);(build_tools/'source.properties').write_text('Pkg.Revision=36.0.0\n');assert safe(props_gate)
    for before,after in [('ApiLevel=37.0','ApiLevel=37.1'),('IsBaseSdk=true','IsBaseSdk=false'),('PreviewSdkInt=0','PreviewSdkInt=1'),('CodeName=','CodeName=CinnamonBun'),('Pkg.Revision=2','Pkg.Revision=3')]:
        props.write_text(good.replace(before,after));assert not safe(props_gate)
    props.write_text(good);(platform/'android.jar').unlink();assert not safe(props_gate)
print('PASS actual SDK stable package rows and exact 37.0 base/preview/revision properties; no package download or install')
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
