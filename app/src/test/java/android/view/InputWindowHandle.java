package android.view;

/** Test-only double for AOSP hidden InputWindowHandle. */
public class InputWindowHandle {
    public int displayId;
    public int inputConfig;
    public int layoutParamsFlags;
    public int layoutParamsType;
    public float alpha = 1f;

    public InputWindowHandle() {}

    public InputWindowHandle(int displayId, int inputConfig, int layoutParamsFlags,
                             int layoutParamsType, float alpha) {
        this.displayId = displayId;
        this.inputConfig = inputConfig;
        this.layoutParamsFlags = layoutParamsFlags;
        this.layoutParamsType = layoutParamsType;
        this.alpha = alpha;
    }
}
