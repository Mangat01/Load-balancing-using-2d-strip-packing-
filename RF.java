import java.util.ArrayList;
import java.util.List;

/**
 * Reverse-Fit (RF) Algorithm for 2D Strip Packing
 *
 * Approximation ratio: RF(I) <= 2 * OPT(I)
 *
 * Steps:
 *  1. Normalise strip width to 1. Stack all items with w > 1/2 at the bottom.
 *  2. Sort remaining items by non-increasing height.
 *  3. Above H0, repeatedly:
 *     a. Pack items left-to-right (forward level) until no room.
 *     b. Pack items right-to-left (reverse level) until cumulative width >= 1/2.
 *     c. Drop the reverse level down until it touches something below.
 */
public class RF {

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

    // ── RF Algorithm ───────────────────────────────────────────────────────────
    static double run(List<Rect> input, List<Rect> placed) {
        double W = STRIP_W;

        // Normalise widths to unit strip
        for (Rect r : input) r.w /= W;

        // Step 1: Separate wide (w > 0.5) and narrow items
        List<Rect> wide   = new ArrayList<>();
        List<Rect> narrow = new ArrayList<>();
        for (Rect r : input) {
            if (r.w > 0.5) wide.add(r); else narrow.add(r);
        }

        // Stack wide items at the bottom
        double H0 = 0;
        for (Rect r : wide) {
            r.x = 0; r.y = H0;
            H0 += r.h;
            placed.add(r);
        }

        // Step 2: Sort narrow by non-increasing height
        narrow.sort((a, b) -> Double.compare(b.h, a.h));

        // Step 3: Pack narrow items above H0
        double curY = H0;
        int idx = 0;

        while (idx < narrow.size()) {

            // (a) Forward level: pack L→R
            double xF = 0, fwdH = 0;
            List<Rect> fwdItems = new ArrayList<>();
            while (idx < narrow.size() && xF + narrow.get(idx).w <= 1.0 + 1e-9) {
                Rect r = narrow.get(idx++);
                r.x = xF; r.y = curY;
                xF   += r.w;
                fwdH  = Math.max(fwdH, r.h);
                fwdItems.add(r);
                placed.add(r);
            }
            if (fwdItems.isEmpty()) break;  // remaining item wider than strip (shouldn't happen)

            double fwdTop = curY + fwdH;

            // (b) Reverse level: pack R→L until cumulative width >= 0.5
            double revW = 0;
            List<Rect> revItems = new ArrayList<>();
            while (idx < narrow.size() && revW < 0.5) {
                revW += narrow.get(idx).w;
                revItems.add(narrow.get(idx++));
            }

            if (!revItems.isEmpty()) {
                // Pass 1: compute each reverse item's x position (right-to-left)
                double[] revX = new double[revItems.size()];
                double xR = 1.0;
                for (int i = revItems.size() - 1; i >= 0; i--) {
                    xR -= revItems.get(i).w;
                    revX[i] = xR;
                }

                // Pass 2: find the maximum floor across all reverse items' columns.
                //         floor must be at least fwdTop so it never overlaps the forward level.
                double floor = fwdTop;
                for (int i = 0; i < revItems.size(); i++) {
                    double rx = revX[i], rw = revItems.get(i).w;
                    for (Rect p : placed) {
                        if (p.x + p.w > rx + 1e-9 && p.x < rx + rw - 1e-9) {
                            floor = Math.max(floor, p.y + p.h);
                        }
                    }
                }

                // Pass 3: actually place reverse items at the computed floor
                double revH = 0;
                for (int i = 0; i < revItems.size(); i++) {
                    Rect r = revItems.get(i);
                    r.x = revX[i];
                    r.y = floor;
                    revH = Math.max(revH, r.h);
                    placed.add(r);
                }
                curY = floor + revH;
            } else {
                curY = fwdTop;
            }
        }

        // Denormalise widths back
        for (Rect r : placed) { r.x *= W; r.w *= W; }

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

        System.out.println("=== Reverse-Fit (RF) Algorithm ===");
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

        // Verify no overlaps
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
