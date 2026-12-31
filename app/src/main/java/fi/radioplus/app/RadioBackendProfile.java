package fi.radioplus.app;

/** Profiles identify inspected APKs, not retail names, CPU models or Android labels. */
enum RadioBackendProfile {
    HCN_CURRENT_31("HCN / 31", false),
    HCN_LEGACY_25("HCN / 25 (experimental)", true),
    TS_AC8259_V115("TS / AC8259 V115 (experimental)",
            "0c9af15504740594734b21e472abb9edbd6875feb50e1b98a8e97e1b6cbbc4cf"),
    TS_825X_V27("TS / 825X UI02 V27 (experimental)",
            "ad6bb86af9ec4b660e2edf38febc51ed04b4c9865aea28f841cace01fdcc6abc"),
    TS_8667Q_V23("TS / 8667Q UI02 V23 (experimental)",
            "9b164f151e7d74ac1b430372a7b75533a43753298d2ac1aaef145df50dfd7918"),
    NWD_222("NWD / RadioService 2.2.2 (experimental)", true),
    NWD_230("K4811 / MCU RadioService 2.3.0 (experimental)", true),
    NWD_G5_242("G5 / MCU RadioService 2.4.2 (experimental)", true),
    SPD_V9_34("SPD / V9 Plus 20260130 (experimental)", true),
    REGLINK_S540("Reglink / S5.40 (control unavailable)", true),
    REGLINK_S574_ASSISTED("Reglink / S5.74 (stock-assisted test)", true),
    UNKNOWN("Unrecognized stock radio", false),
    // Append profiles so previously exported diagnostic ordinals remain meaningful.
    REGLINK_S602_ASSISTED("Reglink / S6.02 (stock-assisted test)", true),
    REGLINK_S618_ASSISTED("Reglink / S6.18 (stock-assisted test)", true),
    NWD_QS8_235("HIZPO/ASSURET QS8 / MCU RadioService 2.3.5 (experimental)", true),
    TS_8667Q_V22("TS / 8667Q UI02 V22 (experimental)",
            "b10030b68be9413a5ca5b74f7c38220cb4fd6daf8e602315e0cf6b6d9be66b14"),
    TS_8667Q_V28("TS / 8667Q UI02 V28 (experimental)",
            "c00cbf1df0b028020451449dbc84ebfd1a5081271bdf2b08e6d10cbf6800962c"),
    TS_8667Q_V48("TS / 8667Q UI02 V48 (experimental)",
            "158c29a329521061e15f8df1b94533bdb13fc7a93c77b27e5ff079bd372a76ab"),
    TS_8667Q_UI05_V36("TS / 8667Q UI05 V36 (experimental)",
            "0e36c7c46f0464eff57fb2ea7b2ff0754028dadf3dfbf1fe8b87500a44e5c67e"),
    TS_8667Q_UI05_V45("TS / 8667Q UI05 V45 (experimental)",
            "939630a6bf96bf6d9e1c0df65bbe321edbf5e4dff5fbbab7b3c0162a7b96a87d"),
    TS_8259P_V94("TS / 8259P UI02 V94 (experimental)",
            "1e7442fa628b2d30e822620bf1e49c9dd26a7b905f1761dd3076ad9bce045b95"),
    // Shares the V7 service prefix, but not its verified steering-wheel behavior.
    HCN_AJ_31("HCN / MT8163 AJ (experimental)", true),
    SYU_250613("FYT / SYU MainServer 25.0613 (experimental)", true),
    QF_EXT("QF / FM (stock-assisted test)", true),
    DUDU_7862_261118("DUDUOS / 7862 261118 · MainServer 26.1113D (experimental)", true),
    // The first 31 entries match the HCN contract. Entry 32 is unused.
    HCN_ZE_31("HCN / UIS8581A ZE (experimental)", true),
    // Both Roadanvi builds and the Junsun V113 preserve the V28 MainUI radio interface.
    TS_8667Q_UI01_V15("TS / Roadanvi F10 Pro 8667Q UI01 V15 (experimental)",
            "9dbdf07bb15f16d06d773e14f0fff8b5a70257918f69cd534d498e49eff21003"),
    TS_8259P_UI01_V13("TS / Roadanvi F10 8259P UI01 V13 (experimental)",
            "0fe8136a86cd78c104a0c3d42b2b836ca78fadbf823e7714948cbc90a125592b"),
    TS_8259P_V113("TS / Junsun 8259P UI02 V113 (experimental)",
            "e35d4aff1b0c7dfa9510e392443455af4a1f36a830f5dbaaa09b3c42f492c5c2"),
    // GKL089 / RK3326, Android 11. im_radio_service in system_server plays FM.
    IMOTOR_GKL089("iMotor / GKL089 V1.09.01 (experimental)", true);

    static final String SYU_SERVER_SHA256 = "369f9cbad17464534e576f767107e17a589f2beff5f6cef016ebfefcf28d4e1e";
    static final String SYU_RADIO_SHA256 = "053e170a1fef02afc939161baa1ff016a21643d7fdb2d9aceaec6da2528baa89";
    // Global_DUDU7862_2611181128_2611061519. The radio icon launches CarFM in com.syu.music.
    static final String DUDU_SERVER_SHA256 = "698cc109fe999699fbc0cf51a850de7a2ded1b7f6b945728b680f76885b41aca";
    static final String DUDU_RADIO_SHA256 = "0dd3a55fad0b2019213056030dd0bb52ca5db72ce790b9b1f7494ffca4a0c43c";
    static final String DUDU_MEDIA_SHA256 = "ce570cffa9b4b23829a0e343f09d5cf08bd59ab9e9ef26094f9f568367720796";

    // V1.09.01-20250907. The commands and audio handling are in the two framework files.
    static final String IMOTOR_PACKAGE = "com.imotor.fmam";
    static final String IMOTOR_RADIO_SHA256 = "f3182266f8b562f0f21898d860a54703e3eb86a2b779832ed6a1bf02ea9c1a80";
    static final String IMOTOR_FRAMEWORK_SHA256 = "be8d78994a898fbfd97690fe689b080822d0c58a0d098ff5726bb55d59015757";
    static final String IMOTOR_SERVICES_SHA256 = "22c57f1a25a376259464510487f35bef96d0df6b834f5fee3b456ed6d11f0318";

    static final String QF_PACKAGE = "com.android.fmradio.ext";
    static final String QF_SHA256 = "a24ee7a764f0c36df14f36b048dd97afe267d5c9ea21b5cec87366308d60bda7";

    // Inspected APK fingerprints only; no vendor binaries or implementations are bundled.
    static final String NWD_QS8_RADIO_SHA256 =
            "83a90b00ed78766888e50d75f11bcc4fe9cc9eaf557f1d42d225639fdf495dcd";
    static final String NWD_QS8_KERNEL_SHA256 =
            "f1eeda781b4d6a758e85de567363b0b4d0c412dbd06e4a4ebca47e597b77d7db";
    // UIS8581A ZA 2025-07-25, ZA 2025-08-25 / 09-03 and ZE 2025-11-12.
    // These three distinct stock APKs use the 25-call map, including the older ZE.
    static final String ZA_20250725_APK_SHA256 =
            "c97ca67521e9ce590eabc2dfbb9cb27a9ad5ed2d23a094bc8a3b0cc3689b170c";
    static final String ZA_20250825_APK_SHA256 =
            "6ba352346f6a4309a213922c8f9262b656cce38fbe72b5a22516105dc8ac34e5";
    static final String ZE_20251112_APK_SHA256 =
            "042fc8c376ed0fffcd7ab002f3ca7fc894a77a578184e447d0b2fe3eb7688b64";
    // Junsun V1 Plus, UIS8581_ZE_2026.03.17.12_6, AutoRadio V.1.0.2512171412.
    static final String ZE_20260317_APK_SHA256 =
            "a79036a1722cda179228e56fc563682ebed9773ef883654e2d8273f3f10d3019";
    static final String V7_APK_SHA256 =
            "6498fcbc187db80043b4a4eac305bee1d0b95af7634eaf89d8e5a564006e44e9";
    // September 2026 firmware appends methods after the compatible first 31.
    static final String V7_20260918_APK_SHA256 =
            "985143a87eb4ad7bcd0f8763c240a013ccba695a1c64e2cc09ff3a0cfa56870b";
    static final String MT8163_APK_SHA256 =
            "e1a505eb5f860382b3aee3e9f664013f92ce939c05942780b73c34c3ac5ce539";
    // Issue #6: V1 PRO.C V.1.0.2409121625 exports the same 25-method service.
    static final String MT8163_20240912_APK_SHA256 =
            "43f1a458b3c741b8d0e2896e678cce064740ff6d240c5de8116826951dc059c0";
    // ATOTO A5L, AutoRadio V.1.0.2504251037: FMPlugService uses the 25-call HCN interface.
    static final String ATOTO_A5L_APK_SHA256 =
            "ffecf326da79c5d64e794f9cca4418e80f80eb30d341b4e173a8ddf36d8c6d1e";
    // AJ 20251011 still uses 25 calls. The 20260715 OTA changes their numbering.
    static final String MT8163_20250919_APK_SHA256 =
            "928dbcf773acefbddb778014a0a017768d593f2ede0d1557df225f85ab9ee53e";
    static final String MT8163_20260617_APK_SHA256 =
            "cfd33701bef5876949f1b3abcdadb3d488f34c870088d9290d9d031f7fafc46d";
    // XTDA72SC-F EU, AJ_2026.10.16.18_3_2424. AutoRadio V.1.0.202609152111-mt8163-beta.
    static final String MT8163_20260915_APK_SHA256 =
            "d879ae8c67f6e917b86632e070e454418ab42bf7c9e4a1c1df15d6d0472b3764";
    static final String NWD_RADIO_SHA256 =
            "0eb6df5e6b090c45895369bdee7112f2ec83042f8d5e37fc5e701ee24e0e7842";
    static final String NWD_KERNEL_SHA256 =
            "e2de2b8da9bfe96a308e38a86fac75d978b7496a795881b8a921fa930b4d8b47";
    static final String NWD_230_RADIO_SHA256 =
            "0bd82481535166987f37d1d876d2d697393afcef3b46f979ec1a60209ac1fcf8";
    static final String NWD_230_KERNEL_SHA256 =
            "429685bf6410ae04f6410a62a5c03be2fb57466a0d5d9615f522d1000da6280b";
    // K4811_NWD_S212851-20261117_192459 retains the same RadioService 2.3.0 APK.
    static final String NWD_230_KERNEL_263_SHA256 =
            "6a6e0343f387b81c560c76727b11c85feeb06dc433229f046b753c12616cb610";
    static final String NWD_G5_RADIO_SHA256 =
            "c25dae04c2819cc7e8267b44432928aa4594c131a28562d57cef7148b9262b07";
    static final String NWD_G5_KERNEL_SHA256 =
            "13dc810da813623bc38c98e1e69f907329da2906983f9f3d547fc4e681948ab1";
    static final String REGLINK_S540_SERVICE_SHA256 =
            "f66aac7196c1256888e46c54e16d50b3c3b5680a020af367a16bea60896a1a9c";
    static final String REGLINK_S540_RADIO_SHA256 =
            "3ec4895e2d1a8145f53c53b984f2cfb0e22e34d82f2745cc4fc54e10802a64a9";
    static final String REGLINK_S540_TUNER_SHA256 =
            "f9bba4d7785a5197dc8097a581ba09423d18af0db7801d3ffc5762e7cf020cb8";
    static final String REGLINK_S574_SERVICE_SHA256 =
            "0e963fcdb73c8360e54fb6c9a42434ff3e9c52aabd61e9d8b83207bfc39f1df1";
    static final String REGLINK_S574_RADIO_SHA256 =
            "5339be867f92841c9530955244b905aaf6a0ec461ac5a8f8ef5f1e94f8832073";
    static final String REGLINK_S602_SERVICE_SHA256 =
            "251e5f5936fd47e4d88dd64e38da9f98b8b09901e08ffd7361a391e367faa557";
    static final String REGLINK_S602_RADIO_SHA256 =
            "900a3d20ef9b8bc2674b745b8cc76a6b5f8847762b79131c6011054746dc8a46";
    static final String REGLINK_S618_SERVICE_SHA256 =
            "fe459f1be7a7da493cac016897f59c223df1ce46bcd6c7963d9d0569f6f925b4";
    static final String REGLINK_S618_RADIO_SHA256 =
            "b9540692ad6f22df4113fba7f8b085eec7afb08a5dbb5d14e2756129ec641b4c";
    static final String REGLINK_S618_TUNER_SHA256 =
            "9ee4780316641db5a8cea46612f224975421b73b2e6ac87fce22b29f1fcab1be";
    static final String SPD_RADIO_SHA256 =
            "955899427a6d437d244dbdedc69b25c313e9ef86e0f2813345fa75ea4f67b57b";
    static final String SPD_FRAMEWORK_SHA256 =
            "92bee3db7797db23610bcc71b36893a323aa4faffc95aa7164887fcc4b6eb09c";
    static final String SPD_SERVICES_SHA256 =
            "5adc3457d2a58d70f950517bffcaf3f79218b5137aa562c5146f351380069e83";

    final String label;
    final boolean experimental;
    final String mainUiSha256;

    RadioBackendProfile(String label, boolean experimental) {
        this.label = label;
        this.experimental = experimental;
        this.mainUiSha256 = null;
    }

    RadioBackendProfile(String label, String mainUiSha256) {
        this.label = label;
        this.experimental = true;
        this.mainUiSha256 = mainUiSha256;
    }

    static boolean isUis8581Legacy(String hash) {
        return ZA_20250725_APK_SHA256.equalsIgnoreCase(hash)
                || ZA_20250825_APK_SHA256.equalsIgnoreCase(hash)
                || ZE_20251112_APK_SHA256.equalsIgnoreCase(hash);
    }

    static RadioBackendProfile forApkSha256(String hash) {
        if (SYU_SERVER_SHA256.equalsIgnoreCase(hash)) return SYU_250613;
        if (DUDU_SERVER_SHA256.equalsIgnoreCase(hash)) return DUDU_7862_261118;
        if (QF_SHA256.equalsIgnoreCase(hash)) return QF_EXT;
        if (IMOTOR_RADIO_SHA256.equalsIgnoreCase(hash)) return IMOTOR_GKL089;
        if (ZE_20260317_APK_SHA256.equalsIgnoreCase(hash)) return HCN_ZE_31;
        if (V7_APK_SHA256.equalsIgnoreCase(hash)
                || V7_20260918_APK_SHA256.equalsIgnoreCase(hash)) return HCN_CURRENT_31;
        if (isUis8581Legacy(hash) || MT8163_APK_SHA256.equalsIgnoreCase(hash)
                || MT8163_20240912_APK_SHA256.equalsIgnoreCase(hash)
                || ATOTO_A5L_APK_SHA256.equalsIgnoreCase(hash)
                || MT8163_20250919_APK_SHA256.equalsIgnoreCase(hash)) return HCN_LEGACY_25;
        if (MT8163_20260617_APK_SHA256.equalsIgnoreCase(hash)
                || MT8163_20260915_APK_SHA256.equalsIgnoreCase(hash)) return HCN_AJ_31;
        for (RadioBackendProfile profile : values()) {
            if (profile.isTs() && profile.mainUiSha256.equalsIgnoreCase(hash)) return profile;
        }
        if (NWD_RADIO_SHA256.equalsIgnoreCase(hash)) return NWD_222;
        if (NWD_230_RADIO_SHA256.equalsIgnoreCase(hash)) return NWD_230;
        if (NWD_QS8_RADIO_SHA256.equalsIgnoreCase(hash)) return NWD_QS8_235;
        if (NWD_G5_RADIO_SHA256.equalsIgnoreCase(hash)) return NWD_G5_242;
        if (SPD_RADIO_SHA256.equalsIgnoreCase(hash)) return SPD_V9_34;
        if (REGLINK_S540_SERVICE_SHA256.equalsIgnoreCase(hash)) return REGLINK_S540;
        if (REGLINK_S574_SERVICE_SHA256.equalsIgnoreCase(hash)) return REGLINK_S574_ASSISTED;
        if (REGLINK_S602_SERVICE_SHA256.equalsIgnoreCase(hash)) return REGLINK_S602_ASSISTED;
        if (REGLINK_S618_SERVICE_SHA256.equalsIgnoreCase(hash)) return REGLINK_S618_ASSISTED;
        return UNKNOWN;
    }

    String stockPackage() {
        if (isSyu()) return "com.syu.ms";
        if (this == QF_EXT) return QF_PACKAGE;
        if (isImotor()) return IMOTOR_PACKAGE;
        if (isSpd()) return "com.spd.radio";
        if (isReglink()) return "com.reglink.services";
        if (isNwd()) return "com.nwd.radio.service";
        return isTs() ? "com.ts.MainUI" : RadioBackendContract.PACKAGE_NAME;
    }

    boolean verifiedSyuPackages(String server, String radio, String media) {
        if (this == DUDU_7862_261118) {
            return DUDU_SERVER_SHA256.equalsIgnoreCase(server) && DUDU_RADIO_SHA256.equalsIgnoreCase(radio)
                    && DUDU_MEDIA_SHA256.equalsIgnoreCase(media);
        }
        return this == SYU_250613 && SYU_SERVER_SHA256.equalsIgnoreCase(server)
                && SYU_RADIO_SHA256.equalsIgnoreCase(radio);
    }

    static boolean verifiedNwdPair(String radioHash, String kernelHash) {
        return (NWD_RADIO_SHA256.equalsIgnoreCase(radioHash)
                && NWD_KERNEL_SHA256.equalsIgnoreCase(kernelHash))
                || (NWD_QS8_RADIO_SHA256.equalsIgnoreCase(radioHash)
                && NWD_QS8_KERNEL_SHA256.equalsIgnoreCase(kernelHash))
                || (NWD_230_RADIO_SHA256.equalsIgnoreCase(radioHash)
                && (NWD_230_KERNEL_SHA256.equalsIgnoreCase(kernelHash)
                || NWD_230_KERNEL_263_SHA256.equalsIgnoreCase(kernelHash)))
                || (NWD_G5_RADIO_SHA256.equalsIgnoreCase(radioHash)
                && NWD_G5_KERNEL_SHA256.equalsIgnoreCase(kernelHash));
    }

    boolean isNwd() { return this == NWD_222 || isNwdMcu(); }

    // These independently inspected service/kernel pairs share the type-0 MCU
    // contract: one-way tuning and source-only audio. Their ARM/AW implementations
    // have different lifecycle requirements and are rejected by NwdRadioApi.
    boolean isNwdMcu() { return this == NWD_230 || this == NWD_QS8_235 || this == NWD_G5_242; }
    boolean isAssistedReglink() {
        return this == REGLINK_S574_ASSISTED || this == REGLINK_S602_ASSISTED || this == REGLINK_S618_ASSISTED;
    }

    boolean usesStock4754Contract(String module) {
        return (this == REGLINK_S602_ASSISTED || this == REGLINK_S618_ASSISTED) && "4754".equals(module);
    }
    boolean isReglink() { return this == REGLINK_S540 || isAssistedReglink(); }
    boolean isSyu() { return this == SYU_250613 || this == DUDU_7862_261118; }
    boolean usesConfirmedSource() { return isSpd() || isSyu() || isImotor(); }
    boolean isImotor() { return this == IMOTOR_GKL089; }
    boolean ignoresRawMediaKeys() { return this == QF_EXT || isNwd() || isReglink() || isSpd() || isSyu(); }
    boolean supportsStationSeek() {
        return this != UNKNOWN && this != QF_EXT && !isReglink() && !isSpd() && !isSyu() && !isNwdMcu();
    }

    static boolean verifiedImotorFramework(String framework, String services) {
        return IMOTOR_FRAMEWORK_SHA256.equalsIgnoreCase(framework)
                && IMOTOR_SERVICES_SHA256.equalsIgnoreCase(services);
    }

    boolean isSpd() { return this == SPD_V9_34; }

    static boolean verifiedSpdDependencies(String framework, String services) {
        return SPD_FRAMEWORK_SHA256.equalsIgnoreCase(framework)
                && SPD_SERVICES_SHA256.equalsIgnoreCase(services);
    }

    static boolean verifiedReglinkTriplet(String services, String radio, String tuner) {
        // S6.18 also replaces mtkradio. Never accept a partially updated set.
        if (REGLINK_S618_SERVICE_SHA256.equalsIgnoreCase(services)) {
            return REGLINK_S618_RADIO_SHA256.equalsIgnoreCase(radio)
                    && REGLINK_S618_TUNER_SHA256.equalsIgnoreCase(tuner);
        }
        return ((REGLINK_S540_SERVICE_SHA256.equalsIgnoreCase(services)
                && REGLINK_S540_RADIO_SHA256.equalsIgnoreCase(radio))
                || (REGLINK_S574_SERVICE_SHA256.equalsIgnoreCase(services)
                && REGLINK_S574_RADIO_SHA256.equalsIgnoreCase(radio))
                || (REGLINK_S602_SERVICE_SHA256.equalsIgnoreCase(services)
                && REGLINK_S602_RADIO_SHA256.equalsIgnoreCase(radio)))
                && REGLINK_S540_TUNER_SHA256.equalsIgnoreCase(tuner);
    }

    boolean isEnabledForDeviceControl() {
        if (this == QF_EXT) return BuildConfig.QF_TEST;
        // An inspected ABI is not proof of safe audio/key ownership. Reglink's
        // stock teardown can mute another client; its native FM path also
        // requires the stock "radio" client name. Do not claim that singleton.
        if (isSyu()) return BuildConfig.SYU_TEST;
        if (isAssistedReglink()) return BuildConfig.REGLINK_STOCK_ASSISTED;
        return this != UNKNOWN && this != NWD_222 && !isReglink();
    }

    boolean isHcn() {
        return this == HCN_CURRENT_31 || this == HCN_LEGACY_25 || this == HCN_AJ_31 || this == HCN_ZE_31;
    }

    boolean isTs() {
        return mainUiSha256 != null;
    }
}
