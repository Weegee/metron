# R8 rules for Metron. The libraries bring their own consumer rules.

# Shizuku starts the helper in its own process by class name and only its binder is called from outside:
# R8 sees neither, and without this rule it strips the constructor and onTransact.
-keep class de.wg.metron.data.shell.ShellUserService {
    <init>(...);
    *;
}
