import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * LevelMatch Algorithm for 2D Strip Packing
 *
 * Practical adaptation of the paper's load-profile idea:
 *  1. Track the current skyline (load profile) across the strip width.
 *  2. Find the longest contiguous segment at the current minimum height.
 *  3. Reuse adjacent reserved segments when possible.
 *  4. Place the rectangle whose width best matches that lowest segment.
 *  5. Place toward the higher adjacent side to encourage longer future lows.
 */
public class MVSF {

    static int STRIP_W = 20;

    // Rectangle
    static class Rect {
        double w, h, x, y;
        int id;
        Rect(int id, double w, double h) { this.id = id; this.w = w; this.h = h; }
        Rect copy() {
            Rect r = new Rect(id, w, h);
            r.x = x;
            r.y = y;
            return r;
        }
    }

    static class Segment {
        int start, end;
        double minHeight;

        Segment(int start, int end, double minHeight) {
            this.start = start;
            this.end = end;
            this.minHeight = minHeight;
        }

        int length() {
            return end - start + 1;
        }
    }

    static double maxHeight(List<Rect> placed) {
        double h = 0;
        for (Rect r : placed) h = Math.max(h, r.y + r.h);
        return h;
    }

    static Segment findLowestSegment(double[] skyline, boolean[] reserved) {
        double minHeight = Double.POSITIVE_INFINITY;
        for (int i = 0; i < skyline.length; i++) {
            if (!reserved[i]) minHeight = Math.min(minHeight, skyline[i]);
        }
        if (!Double.isFinite(minHeight)) return null;

        Segment best = null;
        int i = 0;
        while (i < skyline.length) {
            if (reserved[i] || Math.abs(skyline[i] - minHeight) > 1e-9) {
                i++;
                continue;
            }

            int start = i;
            while (i + 1 < skyline.length &&
                   !reserved[i + 1] &&
                   Math.abs(skyline[i + 1] - minHeight) <= 1e-9) {
                i++;
            }
            int end = i;
            Segment seg = new Segment(start, end, minHeight);
            if (best == null || seg.length() > best.length() ||
                (seg.length() == best.length() && seg.start < best.start)) {
                best = seg;
            }
            i++;
        }
        return best;
    }

    static Segment mergeAdjacentReserved(Segment seg, boolean[] reserved) {
        int start = seg.start;
        int end = seg.end;

        while (start > 0 && reserved[start - 1]) {
            start--;
            while (start > 0 && reserved[start - 1]) start--;
        }
        while (end + 1 < reserved.length && reserved[end + 1]) {
            end++;
            while (end + 1 < reserved.length && reserved[end + 1]) end++;
        }

        return new Segment(start, end, seg.minHeight);
    }

    static Rect chooseBestRect(List<Rect> remaining, int capacity) {
        Rect best = null;
        for (Rect r : remaining) {
            int width = (int)Math.round(r.w);
            if (width <= capacity) {
                if (best == null ||
                    width > (int)Math.round(best.w) ||
                    (width == (int)Math.round(best.w) && r.h > best.h) ||
                    (width == (int)Math.round(best.w) && Math.abs(r.h - best.h) <= 1e-9 && r.id < best.id)) {
                    best = r;
                }
            }
        }
        return best;
    }

    static int choosePlacementStart(Segment seg, int width, double[] skyline) {
        int left = seg.start;
        int right = seg.end - width + 1;
        if (right < left) return -1;

        double leftAdj = left > 0 ? skyline[left - 1] : Double.POSITIVE_INFINITY;
        double rightAdj = seg.end + 1 < skyline.length ? skyline[seg.end + 1] : Double.POSITIVE_INFINITY;

        if (rightAdj > leftAdj + 1e-9) return right;
        return left;
    }

    static double baseHeight(double[] skyline, int start, int width) {
        double base = 0;
        for (int i = start; i < start + width; i++) {
            base = Math.max(base, skyline[i]);
        }
        return base;
    }

    static double run(List<Rect> input, List<Rect> placed) {
        int width = STRIP_W;
        List<Rect> remaining = new ArrayList<>();
        for (Rect r : input) remaining.add(r.copy());

        remaining.sort((a, b) -> {
            int cmpW = Integer.compare((int)Math.round(b.w), (int)Math.round(a.w));
            if (cmpW != 0) return cmpW;
            int cmpH = Double.compare(b.h, a.h);
            if (cmpH != 0) return cmpH;
            return Integer.compare(a.id, b.id);
        });

        double[] skyline = new double[width];
        boolean[] reserved = new boolean[width];

        while (!remaining.isEmpty()) {
            Segment lowest = findLowestSegment(skyline, reserved);
            if (lowest == null) {
                Arrays.fill(reserved, false);
                lowest = findLowestSegment(skyline, reserved);
                if (lowest == null) break;
            }

            Segment candidate = mergeAdjacentReserved(lowest, reserved);
            Rect choice = chooseBestRect(remaining, candidate.length());

            if (choice == null) {
                for (int x = lowest.start; x <= lowest.end; x++) reserved[x] = true;
                continue;
            }

            int rectWidth = (int)Math.round(choice.w);
            int start = choosePlacementStart(candidate, rectWidth, skyline);
            if (start < 0) {
                for (int x = lowest.start; x <= lowest.end; x++) reserved[x] = true;
                continue;
            }

            double y = baseHeight(skyline, start, rectWidth);
            Rect out = choice.copy();
            out.x = start;
            out.y = y;
            placed.add(out);

            for (int x = start; x < start + rectWidth; x++) {
                skyline[x] = y + choice.h;
                reserved[x] = false;
            }

            remaining.remove(choice);
        }

        return maxHeight(placed);
    }

    public static void main(String[] args) {

        List<Rect> items = new ArrayList<>();
        items.add(new Rect(1, 12, 10));
        items.add(new Rect(2,  8,  9));
        items.add(new Rect(3, 10,  8));
        items.add(new Rect(4,  9,  7));
        items.add(new Rect(5,  6,  4));
        items.add(new Rect(6,  5,  6));
        items.add(new Rect(7,  4,  5));
        items.add(new Rect(8,  7,  3));

        List<Rect> placed = new ArrayList<>();
        double height = run(items, placed);

        System.out.println("=== LevelMatch Algorithm ===");
        System.out.println("Strip Width : " + STRIP_W);
        System.out.println("Total Height: " + height);
        System.out.println("\nPlacement details:");
        System.out.printf("%-6s %-10s %-10s %-10s %-10s%n",
                "ID", "Width", "Height", "X", "Y");
        System.out.println("-".repeat(50));
        for (Rect r : placed) {
            System.out.printf("%-6d %-10.1f %-10.1f %-10.1f %-10.1f%n",
                    r.id, r.w, r.h, r.x, r.y);
        }

        boolean ok = true;
        for (int i = 0; i < placed.size(); i++)
            for (int j = i + 1; j < placed.size(); j++) {
                Rect a = placed.get(i), b = placed.get(j);
                if (a.x < b.x + b.w && a.x + a.w > b.x && a.y < b.y + b.h && a.y + a.h > b.y) {
                    System.out.println("[WARNING] Overlap: R" + a.id + " & R" + b.id);
                    ok = false;
                }
            }
        if (ok) System.out.println("\n[OK] No overlaps detected.");
    }
}
