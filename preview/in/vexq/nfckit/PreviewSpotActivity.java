package in.vexq.nfckit;

/** The spot test's result, with made-up numbers. Only in preview builds. */
public class PreviewSpotActivity extends SpotActivity {
    @Override void begin() { resultPage(Spot.BOTTOM, new float[] {0, 0, 0.12f, 0.99f, 0}); }
}
