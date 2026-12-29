set -e
sha256sum -c kit/lib.sha256
sha256sum -c kit/test/runtime.sha256
CP=$(awk '$2 ~ /^rt\/deps/ {print $2}' kit/test/runtime.sha256 | paste -sd:)
CP="$CP:kit/lib/aidl.jar:kit/lib/api.jar:kit/lib/provider.jar:kit/lib/shared.jar"
java -jar ecj.jar -proc:none -1.8 -cp "api37.jar:$CP" -d fast kit/*.java
java -jar ecj.jar -proc:none -1.8 -cp "fast:api37.jar:$CP" -d fast kit/test/DeviceTest.java
timeout -k 3 -s QUIT 90 java -Xmx2400m -Drobolectric.offline=true -Drobolectric.dependency.dir=rt -cp "fast:$CP:rt/framework.jar:models.jar" org.junit.runner.JUnitCore uk.mirrorlab.autolink.DeviceTest
