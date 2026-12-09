package cn.howxu.kubejshandcopy;

/** Preview stand-in. The real helper needs Minecraft's language loader. */
final class PlayerText {
    private PlayerText() { }

    static String tr(String pattern, Object... args) {
        return pattern;
    }
}
