package net.redeorbit.smp.bounty;

/** Repairs the malformed UTF-8/Windows-1252 sequence that MiniMessage reads as legacy formatting. */
final class BountyText {
    private BountyText() {}

    static String sanitizeMiniMessage(String text) {
        return text.replace("\u00c3\u00a7", "\u00e7")
                .replace("\u00c3\u0192\u00c2\u00a7", "\u00e7")
                .replace("\u00c3\u0192\u00c2\u00c2\u00a7", "\u00e7");
    }
}
