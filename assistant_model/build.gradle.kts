// #207: FunctionGemma as a Play AI pack. On demand, so Play fetches it only when someone taps
// Download, and holds it for Wi-Fi. The .litertlm file stays out of git (see src/main/assets).
plugins {
    id("com.android.ai-pack")
}

aiPack {
    packName.set("assistant_model")
    dynamicDelivery {
        deliveryType.set("on-demand")
    }
}
