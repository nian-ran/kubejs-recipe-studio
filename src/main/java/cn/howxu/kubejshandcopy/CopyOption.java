package cn.howxu.kubejshandcopy;

public record CopyOption(String label, String value, int color, boolean section) {
    public static CopyOption section(String title) {
        return new CopyOption(title, "", 0xFFAAAAAA, true);
    }

    public static CopyOption value(String label, String value, int color) {
        return new CopyOption(label, value, color, false);
    }
}
