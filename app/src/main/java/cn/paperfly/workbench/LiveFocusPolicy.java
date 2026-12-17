package cn.paperfly.workbench;

/** Keeps input ownership with the selected card instead of an older virtual display. */
final class LiveFocusPolicy {
    private LiveFocusPolicy() {}

    static int withSharedFocus(int flags,int independentFocusFlag){
        return flags & ~independentFocusFlag;
    }

    static boolean restoreTaskFocusability(String manufacturer,String device,int sdk){
        return sdk==37&&"xiaomi".equalsIgnoreCase(manufacturer)&&"dali".equalsIgnoreCase(device);
    }
}
