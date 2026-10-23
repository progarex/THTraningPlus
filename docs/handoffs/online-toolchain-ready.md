# Local API build toolchain

The Lead restored official .NET 10 SDK 10.0.402 and runtime 10.0.13 to
`C:\Users\CristianLiberona\.dotnet`.
The Windows archive matched SHA512 in Microsoft's official 10.0 release metadata.
Invoke that `dotnet.exe` explicitly; the system installation still has no SDK.
No machine-global tool/environment changes were made.

Lead owns SQL execution, package deployment and emulator/ADB. API engineer may
run local build/tests, Android engineer alone may run Gradle until its handoff.
Deployment helpers now exist under `infra/azure`, but do not run them from agents.
