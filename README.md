# F56 Auto Link
**An AI-assisted Android Auto integration for a 2021 MINI Cooper SE.**

Personal engineering project | December 2026 | Java, Android, Python, USB and Bluetooth

## The challenge

My MINI supported Apple CarPlay but lacked native Android Auto support. Its built-in navigation was also sending me towards outdated routes and road closures. I wanted live Google Maps directions, music and access to the car's existing controls while keeping the factory head unit and vehicle unchanged.

As an electrical and electronic engineering student, I treated this as a systems integration problem. I defined the requirements, researched the limitations with AI assistance, tested successive builds on my Pixel 9a and MINI, and used the behaviour I observed to guide development.

## What I achieved

- Displayed Android Auto, including Google Maps and Spotify, on the original MINI dashboard using a phone-side integration.
- Isolated the receiver on a landscape virtual display so navigation could stay visible during calls, app changes and phone locking.
- Used the existing rotary controller to move through and select Android Auto controls, including reverse traversal and a cursor fallback for controls that could not be reached using normal focus navigation.
- Kept the vehicle hardware and software unchanged and retained Bluetooth audio.
- Added display-connection supervision, image freshness diagnostics and conditional USB/Bluetooth recovery in the latest experimental build.

## System architecture

```mermaid
flowchart LR
    A["Android Auto"] --> B["Open Headunit"]
    B --> C["Landscape virtual display"]
    C --> D["F56 Auto Link"]
    D <-->|"USB or Bluetooth data"| E["MINI dashboard"]
```

Open Headunit runs in self mode on the Pixel. Auto Link captures its dedicated display and uses the existing MINI companion-app data connection to present images on the factory screen. Rotary events follow the reverse path and are translated into receiver input. Shizuku provides the ADB-authorised display and input operations. Phone calls and music continue through the existing Android and vehicle audio pairing.

The design deliberately separates the receiver session from the car data connection, allowing the latter to be reopened without intentionally stopping navigation.

## Engineering decisions

| Challenge | Design response |
| --- | --- |
| Navigation disappears during calls or other app use | Dedicated landscape virtual display |
| Restricted dashboard input | Map rotary events to relative navigation and input; use a cursor when focus misses a control |
| Wireless display can lag behind a live phone preview | Track source-image age independently from completed MINI image-submission calls; adapt JPEG quality and discard superseded work |
| Transport interruptions | Prefer USB, confirm failure, retry the existing route, probe the alternative and back off after failed handovers |
| Existing vehicle must remain unchanged | Work entirely through the phone and the existing companion data connection; no vehicle firmware or hardware modifications |

## Testing and evidence

- **In-car testing of earlier iterations:** the landscape receiver remained visible during phone calls and while locked, USB display was responsive, music/calls continued over Bluetooth, and the rotary/cursor controls worked on the user's MINI. These observations drove multiple refinements.
- **Latest build (v16):** 83 automated tests passed in a simulated Android environment using JUnit and Robolectric. Coverage includes rotary traversal, stale frames, connection failures, manual and automatic switching, and recovery after a rejected handover.
- **Important distinction:** the final build's automated fault cases were simulated. They do not establish real-car Bluetooth performance or prove that the physical dashboard rendered each acknowledged frame.

[Recorded test output](kit/test/result.txt) · [Technical documentation and build instructions](kit/README.md) · [User guide](kit/Guide.md)

| Simulated connected state | Simulated stalled display |
| --- | --- |
| ![Connected state with synthetic map](kit/test/bt-connected.png) | ![Stalled image warning with synthetic map](kit/test/bt-stalled.png) |

*Screenshots from simulated UI tests with synthetic map data, not photographs of the car.*

## Source overview

| File | Purpose |
| --- | --- |
| [Board.java](kit/Board.java), [MapHost.java](kit/MapHost.java) | Separate receiver display, capture and operation |
| [Dial.java](kit/Dial.java), [Controller.java](kit/Controller.java) | Rotary and cursor input mapping |
| [Cable.java](kit/Cable.java), [MiniLink.java](kit/MiniLink.java) | Companion communication and connection supervision |
| [LinkWatch.java](kit/LinkWatch.java), [RoutePlan.java](kit/RoutePlan.java) | Transfer monitoring and failover decisions |
| [Picture.java](kit/Picture.java), [Capture.java](kit/Capture.java) | Image processing and transfer |
| [Panel.java](kit/Panel.java), [Skin.java](kit/Skin.java) | Phone interface |
| [DeviceTest.java](kit/test/DeviceTest.java) | Automated tests |

This is a source snapshot of the v16 experiment, not a conventional Gradle project. Read the [build instructions](kit/README.md#build-and-checks) for the pinned open-source base application, tools and dependencies. The repository does not contain the original or modified APK, the signing key, passwords, vehicle identifiers, personal navigation history or any proprietary head-unit software.

## Limitations

This is an independent educational prototype, neither an official Android Auto receiver nor an official MINI product. Actual compatibility depends on the phone, MINI companion app and head unit. The latest recovery logic cannot guarantee that MINI will expose another data connection. Raw dashboard touch input was not established on this head unit. A successful image submission cannot prove that the dashboard is current. Ignore a frozen or delayed map and use the phone only while safely parked. This prototype is not safety-certified or production-ready.

## Acknowledgements

- [BimmerGestalt IDriveConnectAddons](https://github.com/BimmerGestalt/IDriveConnectAddons) and [IDriveConnectKit](https://github.com/BimmerGestalt/IDriveConnectKit) are the foundation of the existing display and connection integration. The original MIT licence is retained in [kit/LICENSE](kit/LICENSE).
- [Open Headunit](https://github.com/andreknieriem/open-headunit) supplies the separate Android Auto receiver and is used unmodified.
- [Shizuku](https://github.com/RikkaApps/Shizuku) supplies the authorised Android service access. Its MIT licence is retained in [kit/Shizuku-LICENSE](kit/Shizuku-LICENSE).
- ChatGPT assisted with research, implementation, debugging, interface design and simulated tests. I directed requirements, tested the prototype on the vehicle and provided iterative feedback.

The project demonstrates practical problem-solving, systems integration, iterative development, an understanding of interface constraints and verification.
