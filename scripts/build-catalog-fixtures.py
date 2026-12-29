#!/usr/bin/env python3
"""Build isolated installed launcher-entry fixtures for Android catalog tests."""
import os
from spoken_names import ALIASES
from pathlib import Path
import subprocess
sdk = Path(os.environ['ANDROID_SDK_ROOT'])
tools = sdk / 'build-tools' / os.environ.get('BUILD_TOOLS_VERSION', '35.0.1')
platform = sdk / 'platforms' / ('android-'+os.environ.get('ANDROID_PLATFORM','36')) / 'android.jar'
root = Path('build/catalog-fixtures')
root.mkdir(parents=True, exist_ok=True)
def run(*args):
    subprocess.run([str(a) for a in args], check=True)
source = root/'Entry.java'
source.write_text('''package dev.inkthrum.fixture;
public class Entry extends android.app.Activity {
    public void onCreate(android.os.Bundle state){super.onCreate(state);render();}
    public void onNewIntent(android.content.Intent intent){super.onNewIntent(intent);setIntent(intent);render();}
    private void render(){android.widget.TextView text=new android.widget.TextView(this);text.setText("Catalog fixture launched: "+getIntent().getComponent().getClassName());setContentView(text);}
}
''')
classes=root/'classes';classes.mkdir(exist_ok=True)
dex=root/'dex';dex.mkdir(exist_ok=True)
run('javac','-source','8','-target','8','-Xlint:-options','-bootclasspath',str(tools/'core-lambda-stubs.jar')+':'+str(platform),'-d',classes,source)
run(tools/'d8','--min-api','30','--lib',platform,'--output',dex,*classes.rglob('*.class'))
for name, package, count, version, label in [('spoken','dev.inkthrum.spoken',len(ALIASES),1,'Spoken'),('large','dev.inkthrum.catalogfixture',800,1,'Catalog item'),('change-old','dev.inkthrum.changefixture',1,1,'Catalog change old'),('change-new','dev.inkthrum.changefixture',1,2,'Catalog change new'),('invalid-label','dev.inkthrum.invalidfixture',1,1,'Z'*257)]:
    folder=root/name;folder.mkdir(exist_ok=True)
    manifest=folder/'AndroidManifest.xml'
    def title(i):
        if name == 'spoken':
            return ALIASES[i]
        return f"{label} {i:03}" if count > 1 else label
    aliases=''.join(f'<activity-alias android:name=".Item{i:03}" android:targetActivity="dev.inkthrum.fixture.Entry" android:exported="true" android:label="{title(i)}"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity-alias>' for i in range(count))
    manifest.write_text(f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{package}" android:versionCode="{version}" android:versionName="{version}"><uses-sdk android:minSdkVersion="30" android:targetSdkVersion="36"/><application android:label="Catalog fixture"><activity android:name="dev.inkthrum.fixture.Entry" android:exported="true" android:launchMode="singleTask"/>{aliases}</application></manifest>')
    unsigned=folder/'unsigned.apk';aligned=folder/'aligned.apk'
    run(tools/'aapt2','link','-I',platform,'--manifest',manifest,'-o',unsigned)
    subprocess.run(['zip','-q',str(unsigned.resolve()),'classes.dex'],cwd=dex,check=True)
    run(tools/'zipalign','-f','4',unsigned,aligned)
    run(tools/'apksigner','sign','--ks','build/debug.keystore','--ks-pass','pass:android','--out',root/(name+'.apk'),aligned)
