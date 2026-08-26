import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Steinberg's Algorithm (M) for 2D Strip Packing
 *
 * Approximation ratio: M(I) <= 2 * OPT(I)
 *
 * Recursively divides the packing area into sub-boxes.
 * Two key conditions drive the recursion:
 *   Condition A: if max-item-width > W/2  → vertical split
 *   Condition B: if max-item-height > H/2 → horizontal split
 *   Default     : halve by sorted area and recurse both halves
 *
 * The height H is estimated as H = max(max_h, 2*totalArea/W).
 */
public class Steinberg {

    static int STRIP_W = 20;

    // ── Rectangle ──────────────────────────────────────────────────────────────
    static class Rect {
        double w, h, x, y;
        int id;
        Rect(int id, double w, double h) { this.id = id; this.w = w; this.h = h; }
    }

    // ── Helper ─────────────────────────────────────────────────────────────────
    static double maxHeight(List<Rect> placed) {
        double h = 0;
        for (Rect r : placed) h = Math.max(h, r.y + r.h);
        return h;
    }

    /** Fallback: NFDH placement within a sub-box starting at (x0, y0). */
    static void nfdhPlace(List<Rect> items, double x0, double y0, double W, List<Rect> placed) {
        items.sort((a, b) -> Double.compare(b.h, a.h));
        double xCur = x0, yCur = y0, lvH = 0;
        for (Rect r : items) {
            if (xCur + r.w > x0 + W + 1e-9) {
                yCur += lvH; xCur = x0; lvH = 0;
            }
            r.x = xCur; r.y = yCur;
            xCur += r.w;
            lvH = Math.max(lvH, r.h);
            placed.add(r);
        }
    }

    // ── Steinberg Recursive Packer ─────────────────────────────────────────────
    static void pack(List<Rect> items, double x0, double y0,
                     double W, double H, List<Rect> placed) {
        if (items.isEmpty()) return;
        if (items.size() == 1) {
            Rect r = items.get(0);
            r.x = x0; r.y = y0;
            placed.add(r);
            return;
        }

        double totalArea = 0, maxW = 0, maxH = 0;
        for (Rect r : items) {
            totalArea += r.w * r.h;
            maxW = Math.max(maxW, r.w);
            maxH = Math.max(maxH, r.h);
        }

        // Condition A: a wide item exists → vertical split
        if (maxW > W / 2.0) {
            Rect big = items.stream()
                          .max(Comparator.comparingDouble(r -> r.w)).get();
            big.x = x0; big.y = y0;
            placed.add(big);

            List<Rect> rest = new ArrayList<>(items);
            rest.remove(big);
            if (!rest.isEmpty()) {
                double remH = H - big.h;
                if (remH > 1e-9)
                    pack(rest, x0, y0 + big.h, W, remH, placed);
                else
                    nfdhPlace(rest, x0, y0 + big.h, W, placed);
            }
            return;
        }

        // Condition B: a tall item exists → horizontal split
        if (maxH > H / 2.0) {
            List<Rect> tall = new ArrayList<>(), rest = new ArrayList<>();
            for (Rect r : items) {
                if (r.h > H / 2.0) tall.add(r); else rest.add(r);
            }

            // Place tall items side by side along y0
            double xCur = x0;
            double tallMaxH = 0;
            for (Rect r : tall) {
                r.x = xCur; r.y = y0;
                xCur += r.w;
                tallMaxH = Math.max(tallMaxH, r.h);
                placed.add(r);
            }
            double usedW = xCur - x0;

            if (!rest.isEmpty()) {
                // Try right side of tall block first
                if (W - usedW >= rest.stream().mapToDouble(r -> r.w).max().orElse(0)) {
                    pack(rest, xCur, y0, W - usedW, H, placed);
                } else {
                    // Place above the tall block
                    pack(rest, x0, y0 + tallMaxH, W, H - tallMaxH, placed);
                }
            }
            return;
        }

        // Default: sort by height desc, split list in half, recurse
        items.sort((a, b) -> Double.compare(b.h, a.h));
        double H1 = Math.max(items.get(0).h, H / 2.0);

        List<Rect> bottom = new ArrayList<>(), top = new ArrayList<>();
        double accArea = 0;
        for (Rect r : items) {
            if (accArea < totalArea / 2.0) { bottom.add(r); accArea += r.w * r.h; }
            else top.add(r);
        }
        if (bottom.isEmpty()) bottom.add(top.remove(0));

        pack(bottom, x0, y0,      W, H1,      placed);
        pack(top,    x0, y0 + H1, W, H - H1,  placed);
    }

    // ── Run ────────────────────────────────────────────────────────────────────
    static double run(List<Rect> input, List<Rect> placed) {
        double W = STRIP_W;
        double totalArea = 0, maxW = 0, maxH = 0;
        for (Rect r : input) {
            totalArea += r.w * r.h; maxW = Math.max(maxW, r.w); maxH = Math.max(maxH, r.h);
        }
        double H = Math.max(maxH, 2.0 * totalArea / W);
        pack(new ArrayList<>(input), 0, 0, W, H, placed);
        return maxHeight(placed);
    }

    // ── Main ───────────────────────────────────────────────────────────────────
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

        System.out.println("=== Steinberg's Algorithm (M) ===");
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
            for (int j = i+1; j < placed.size(); j++) {
                Rect a = placed.get(i), b = placed.get(j);
                if (a.x < b.x+b.w && a.x+a.w > b.x && a.y < b.y+b.h && a.y+a.h > b.y) {
                    System.out.println("[WARNING] Overlap: R" + a.id + " & R" + b.id);
                    ok = false;
                }
            }
        if (ok) System.out.println("\n[OK] No overlaps detected.");
    }
}
