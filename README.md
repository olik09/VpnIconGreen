# VpnIconGreen

An LSPosed module that colors the status bar's signal icon while a VPN is on, including VPNs that root
apps run without Android's VPN API. Green by default, or any color you like.

| State | Wi-Fi icon | Mobile signal icon |
|---|---|---|
| VPN on, Wi-Fi connected | 🟢 Colored | Unchanged |
| VPN on, no Wi-Fi | – | 🟢 Colored |
| VPN off | Unchanged | Unchanged |

**[Download the latest version](https://github.com/olik09/VpnIconGreen/releases/latest)**

## Features

- **Normal VPN apps**: everything that uses Android's VPN API
- **Root VPNs**: TPROXY proxies, which have no interface, and root tunnels of any name
- **Whole icon**: the 5G label and the combined dual-SIM icon of ColorOS / OxygenOS are colored too
- **Settings**: a color each for light and dark theme, and a switch each for Wi-Fi and mobile signal
- **Transparency**: a slider to let the background shine through
- **Gradient** (Android 12 and newer): fade into a second color, the icon's own color or nothing, with a slider for how much
  of the icon your color fills
- **Status**: the app shows whether the module is running, which icons it found and how it detected the VPN
- **Light**: runs inside SystemUI only, needs no root access of its own, and pauses while the screen is off

## Gradient and transparency

<img src="docs/gradient.png" width="640" alt="How the color fades with each choice of second color, thickness, direction and transparency">

<img src="docs/settings.png" width="300" alt="The settings for color, transparency and gradient">

## Requirements

- Android 8.0 to 17 (API 26 to 37)
- A rooted phone with LSPosed, in a version that supports your Android version

| System | Status |
|---|---|
| Android 17 | Mobile signal, 5G label, root VPN, colors and gradient tested in the real status bar of an emulator |
| ColorOS 17 (Android 17) | Works on the OnePlus 15 |
| OxygenOS 17 (Android 17) | Should work like ColorOS 17. Not tested |
| HyperOS 4.0 (Android 17) | The original module was tested on it. This version was not |
| Other systems, Android 8.0 to 16 | Should work if the system uses Android's usual status bar icons. Not tested |

Reports about other phones are welcome.

## Installation

1. Uninstall the original VpnIconGreen if you have it. It is signed with another key.
2. Download the APK from [Releases](https://github.com/olik09/VpnIconGreen/releases/latest) and install it.
3. In LSPosed, enable **VpnIconGreen** with only **SystemUI** (`com.android.systemui`) as its scope.
4. Reboot.
5. Open VpnIconGreen. It should say **Module is running**.
6. Connect your VPN. The icon changes color within about 3 seconds.

## If the icon does not change color

Open the app and look at the card at the top:

| It says | Meaning |
|---|---|
| Module is not running | Enable it in LSPosed with only SystemUI as its scope, and reboot |
| `VPN: off` while your VPN is on | The VPN was not detected |
| `Icons: 0 Wi-Fi` or `0 mobile` | Your system uses other views for its icons |
| `cannot read ...` | The system refused one of the checks |

Tap the card to copy it, and include it when you report a problem. The LSPosed log has the same information.

## How it works

**Icons.** The module recognises the signal views by their class when SystemUI adds them, and by the
resource IDs around them on systems with other classes. It then draws the whole view through a color
filter, or with the gradient laid over it. The system's own colors stay as they are underneath, so they are back as soon as the VPN is off.

**VPN.** Any one of these counts as a VPN:

1. A network that Android reports as a VPN
2. A running interface with a usual tunnel name, such as `tun0` or `wg0`
3. A routing rule that sends marked traffic to a local proxy (TPROXY)
4. A routing rule that sends marked traffic into a tunnel, whatever its name

**Settings.** The app sends them to the module in SystemUI, which keeps a copy. The app does not need to run.

It checks every 3 seconds while the screen is on, and right away when a network comes or goes.

## Known limitations

- The icon shows that traffic is set up to go through a VPN, not that the VPN server answers.
- A root proxy that only uses NAT redirection is not detected.
- A kernel WireGuard tunnel with a name of its own may not be detected if Android's own routing rules lead to it.

## Build

Needs JDK 17 or newer, `zip`, `curl` and the Android SDK with build-tools and a platform.

```bash
export ANDROID_HOME=/path/to/android-sdk
./build.sh       # makes build/VpnIconGreen.apk
./test/run.sh    # needs root on Linux; checks the detection against the real kernel
```

The first build makes `release.keystore`. Keep it, and keep it private: updates have to be signed with the same key.

## Credits and license

Based on [VpnIconGreen](https://github.com/Yuan98724/VpnIconGreen) by Yuan98724, changed in January 2027:
new VPN detection, icon recognition and coloring. The settings screen comes from the original's version 2.0. Licensed under [GPL-3.0](LICENSE), like the original.
