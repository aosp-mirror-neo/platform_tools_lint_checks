## What is a PCC sandbox and should your code be PCC aware?
PCC (Private Compute Core) is a sandboxed environment where components can access raw ambient data (such as microphone, camera, and screen content). The components within PCC execute in an isolated environment without access to the internet.

Components (such as activities, services, receivers, and providers) executing within the sandbox run in a separate PID and with a **different UID from the host application**. They also have their own isolated persistent storage. When the UID for a PCC component is requested, it will be in the PCC UID range, which does not overlap with the application UID range.

If a PCC component and its corresponding non-PCC component should be treated as the same entity, consider making your UID checks PCC-aware; otherwise, suppress the finding with `@SuppressLint`.

AI to rescue: Consider using the `caller-checks` skill to fix/assess your code.

### Examples of scenario where PCC awareness makes sense:
- **Permissions**: If a user has granted location access via the permissions dialog to the non-PCC component, the system should not display another permission dialog when the PCC component requests the same permission. Because the user is unaware of the distinction between PCC and non-PCC components, it makes sense to treat both as a single entity.
### Examples of scenarios where PCC awareness does not make sense:
- **Data Isolation**: For security reasons, the storage of PCC and non-PCC components must be isolated. A non-PCC component should not have access to a PCC component’s persistent storage (and vice versa). In this scenario, they must be treated as separate entities.

### Important APIs:
Mathematically, `pccUid = regularUid + 20000`. However, this is an implementation detail, and developers should instead rely on the following APIs for conversion:
1. `Process.getAppUidForPrivateComputeCoreUid`: returns the app UID corresponding to a Private Compute Core UID.
1. `Process.getPrivateComputeCoreUidForAppUid`: returns the Private Compute Core UID corresponding to an app UID.
1. `Process.isPrivateComputeCoreUid`: returns whether the provided UID belongs to components running in a Private Compute Core sandbox process.
