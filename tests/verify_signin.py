"""Check stock camera dexdump -d output for the sign-in timeout hook."""
import re
import sys
from pathlib import Path

classes = {}
for file in sys.argv[1:]:
    for block in Path(file).read_text(encoding="utf8", errors="replace").split("Class descriptor  : 'L")[1:]:
        name = block.split(";")[0].split("/")[-1]
        if name in ("WMSigninSelectView", "WMLocationProvider", "WMLocationProvider$WMLocation"):
            classes[name] = {m[1]: (m[2], part) for part in block.split("    #")
                             if (m := re.search(r"name +: '([^']+)'\s+type +: '([^']+)'", part))}
view = classes["WMSigninSelectView"]
for key, sig in {
    "mContext":"Landroid/content/Context;", "mViewContainer":"Landroid/view/ViewGroup;",
    "mSigninSearching":"Z", "onSigninTimeout":"()V", "showSigninNetworkException":"()V",
    "isWmSignInMapShow":"()Z", "isSigninLocationStatusText":"(Ljava/lang/String;)Z",
    "updateSigninAddressUI":"(Ljava/lang/String;Ljava/lang/String;)V"
}.items():
    assert view[key][0] == sig, key
timeout = view["onSigninTimeout"][1]
assert timeout.index(";.updateSigninAddressUI:") < timeout.index(";.showSigninNetworkException:")
assert ";.syncSigninAddressToTemplate:" in view["updateSigninAddressUI"][1]
provider = classes["WMLocationProvider"]
assert provider["getInstance"][0].endswith("/WMLocationProvider;")
assert provider["getWMLocation"][0].endswith("/WMLocationProvider$WMLocation;")
assert classes["WMLocationProvider$WMLocation"]["getLocationStr"][0].endswith("Ljava/lang/String;")
assert "getLocationStr:()Ljava/lang/String;" in classes["WMLocationProvider$WMLocation"]["getLocationStr"][1] or "getLocationStr:()Ljava/lang/String;" in Path(sys.argv[1]).read_text(encoding="utf8", errors="replace")
print("PASS sign-in fields, methods, timeout order and stock template sync")
