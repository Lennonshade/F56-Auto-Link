#!/bin/bash
set -eu
sha256sum -c kit/lib.sha256
mkdir -p classes dex
java -jar apktool.jar d -f base.apk -o unpack
python3 kit/patch.py
java -jar ecj.jar -proc:none -1.8 -cp api37.jar:kit/lib/aidl.jar:kit/lib/api.jar:kit/lib/provider.jar:kit/lib/shared.jar -d classes kit/*.java
java -cp r8.jar com.android.tools.r8.D8 --min-api 33 --lib android.jar --output dex kit/lib/*.jar classes/uk/mirrorlab/autolink/*.class
cp dex/classes.dex unpack/classes4.dex
java -jar apktool.jar b unpack -o lab.apk
unzip -Z1 lab.apk | grep '^classes4.dex$'
