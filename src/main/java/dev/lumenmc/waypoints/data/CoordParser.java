package dev.lumenmc.waypoints.data;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads coordinates out of free text: "120 64 -300", "120, 64, -300", "x: 1 y: 2 z: 3", "XYZ: 1.5 / 64 / -3.2",
 * or the F3+C clipboard command "/execute in minecraft:the_nether run tp @s 12.5 64.0 -7.9 0.0 0.0".
 */
public final class CoordParser {
    public record Result(int x, int y, int z, @Nullable String dimension) {
    }

    private static final Pattern NUMBER = Pattern.compile("(?<![\\w.])-?\\d+(?:\\.\\d+)?");
    private static final Pattern DIMENSION = Pattern.compile("\\bin\\s+([a-z0-9_.-]+:[a-z0-9_./-]+)");
    private static final Pattern LABELLED = Pattern.compile("(?i)\\b([xyz])\\s*[:=]\\s*(-?\\d+(?:\\.\\d+)?)");

    private CoordParser() {
    }

    public static @Nullable Result parse(@Nullable String text) {
        if (text == null || text.isBlank()) return null;
        String dimension = null;
        Matcher d = DIMENSION.matcher(text);
        if (d.find()) dimension = d.group(1);

        Double x = null, y = null, z = null;
        Matcher l = LABELLED.matcher(text);
        while (l.find()) {
            double v = Double.parseDouble(l.group(2));
            switch (Character.toLowerCase(l.group(1).charAt(0))) {
                case 'x' -> x = v;
                case 'y' -> y = v;
                default -> z = v;
            }
        }
        if (x != null && y != null && z != null) return result(x, y, z, dimension);

        // Unlabelled: take the numbers after a "tp @s" if present, else all numbers; the first three are x y z.
        String body = text;
        int tp = text.indexOf("@s");
        if (tp >= 0) body = text.substring(tp + 2);
        else if (dimension != null) body = text.substring(text.indexOf(dimension) + dimension.length());
        List<Double> numbers = new ArrayList<>();
        Matcher n = NUMBER.matcher(body);
        while (n.find()) numbers.add(Double.parseDouble(n.group()));
        if (numbers.size() == 2) return result(numbers.get(0), 64, numbers.get(1), dimension); // "x z" only
        if (numbers.size() < 3) return null;
        return result(numbers.get(0), numbers.get(1), numbers.get(2), dimension);
    }

    private static Result result(double x, double y, double z, @Nullable String dimension) {
        return new Result((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), dimension);
    }
}
