"""Check the Open Headunit source used to design the v12 rotary controls.
No copy of the receiver is installed, bundled, patched or run by this script.
"""
from pathlib import Path
import hashlib
import sys

root = Path(sys.argv[1]) / 'app/src/main/java/com/andrerinas/openheadunit'
# andreknieriem/open-headunit tag v.4.2.2, commit 96049381a7450c70efab8110d40a123a143edb40
files = {
    'aap/AapProjectionActivity.kt': 'b0cb558a1228ef459203c6f329f702d044a958e2c71c1840db9edfa44a5464f5',
    'connection/CommManager.kt': 'ec392e92a564f0cd69640293b8b0a398a106ef46fb7131e923a26b227ff43d1f',
    'input/KeyCode.kt': '616ef099c9244fcb63b5fcfb81471a5fc59301f375e475bd8959e5ca532691eb',
    'aap/AapTransport.kt': '1578d528cd2efaf9fb1a9bd8fccd74451e14c7dc64daa4413df4f3c55c18a18e',
    'aap/protocol/messages/ServiceDiscoveryResponse.kt': 'b27be1512e4379568736f5aff206a00b9d0062f01ef9e281a3776da18cded8ee',
    'aap/protocol/messages/ScrollWheelEvent.kt': 'c3818dc3c680b940e80c889f0e2a751283cc7449d8617c9345b7dd73d249ede7',
}
for path, digest in files.items():
    if hashlib.sha256((root/path).read_bytes()).hexdigest() != digest:
        sys.exit('Source differs from reviewed 4.2.2 revision. Check ' + path)
print('Open Headunit 4.2.2 source match for all six reviewed input files.')
keys = (root/'input/KeyCode.kt').read_text()
for key in ('KEYCODE_SOFT_LEFT','KEYCODE_SOFT_RIGHT','65536'):
    assert key in keys
transport = (root/'aap/AapTransport.kt').read_text()
assert 'KEYCODE_SOFT_LEFT) -1 else 1' in transport
assert 'send(ScrollWheelEvent(ts, delta))' in transport
event = (root/'aap/protocol/messages/ScrollWheelEvent.kt').read_text()
assert 'KEYCODE_SCROLL_WHEEL = 65536' in event and 'setDelta(delta)' in event
print('Static check passed for signed wheel steps and rotary event ID 65536.')
