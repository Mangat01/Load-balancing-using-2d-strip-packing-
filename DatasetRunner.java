import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

/**
 * ================================================================
 *  DatasetRunner.java
 *  Runs all 9 strip-packing algorithms on multiple datasets
 *  and prints a comparison table.
 *
 *  Algorithms:
 *   1. NFDH  – Next Fit Decreasing Height
 *   2. FFDH  – First Fit Decreasing Height
 *   3. BFDH  – Best Fit Decreasing Height
 *   4. BL    – Bottom-Left
 *   5. RF    – Reverse-Fit
 *   6. Steinberg (M)
 *   7. SF    – Split-Fit
 *   8. Sleator
 *   9. UD    – Baker's Up-Down
 * ================================================================
 */
public class DatasetRunner {

    static final int STRIP_W = 20;
    static final Path DEFAULT_DATASET_CSV = Paths.get("dataset.csv");
    static final Path DEFAULT_WORKBOOK = Paths.get("test_data_2Dstrip.xls");

    // ════════════════════════════════════════════════════════════
    //  Shared Data Structures
    // ════════════════════════════════════════════════════════════

    static class Rect {
        double w, h, x, y;
        int id;
        Rect(int id, double w, double h) { this.id = id; this.w = w; this.h = h; }
        Rect copy() { Rect c = new Rect(id,w,h); c.x=x; c.y=y; return c; }
    }

    static class Level {
        double baseline, height, usedW, stripW;
        List<Rect> items = new ArrayList<>();
        Level(double b, double sw) { baseline=b; stripW=sw; }
        double remaining() { return stripW - usedW; }
        boolean fits(Rect r) { return r.w <= remaining() + 1e-9; }
        void place(Rect r) { r.x=usedW; r.y=baseline; usedW+=r.w; height=Math.max(height,r.h); items.add(r); }
        void placeAt(Rect r, double xOff) { r.x=xOff+usedW; r.y=baseline; usedW+=r.w; height=Math.max(height,r.h); items.add(r); }
        double top() { return baseline + height; }
        double maxItemW() { return items.stream().mapToDouble(r->r.w).max().orElse(0); }
    }

    static class Result {
        String name;
        double height;
        long   timeNs;
        Result(String n) { name=n; }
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

    static class DatasetCase {
        String sheet;
        String instance;
        double stripWidth;
        List<Rect> items = new ArrayList<>();

        DatasetCase(String sheet, String instance, double stripWidth) {
            this.sheet = sheet;
            this.instance = instance;
            this.stripWidth = stripWidth;
        }

        String label() {
            return sheet + " / " + instance;
        }
    }

    interface AlgorithmRunner {
        Result run(List<Rect> items, double stripWidth);
    }

    // ════════════════════════════════════════════════════════════
    //  Utility
    // ════════════════════════════════════════════════════════════

    static List<Rect> copy(List<Rect> src) {
        List<Rect> out = new ArrayList<>();
        for (Rect r : src) out.add(r.copy());
        return out;
    }

    static double maxH(List<Rect> p) {
        double h=0; for (Rect r:p) h=Math.max(h,r.y+r.h); return h;
    }

    static List<Rect> byHeightDesc(List<Rect> src) {
        List<Rect> s = new ArrayList<>(src);
        s.sort((a,b)->Double.compare(b.h,a.h));
        return s;
    }

    static List<Level> ffdhLevels(List<Rect> grp, double baseY, double W) {
        List<Rect> sorted = byHeightDesc(grp);
        List<Level> lvs = new ArrayList<>();
        for (Rect r : sorted) {
            boolean placed = false;
            for (Level lv : lvs) { if(lv.fits(r)){ lv.place(r); placed=true; break; } }
            if (!placed) {
                double b = lvs.isEmpty() ? baseY : lvs.get(lvs.size()-1).top();
                Level lv = new Level(b, W); lv.place(r); lvs.add(lv);
            }
        }
        return lvs;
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
            while (i + 1 < skyline.length && !reserved[i + 1] &&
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

    static Rect chooseLevelMatchRect(List<Rect> remaining, int capacity) {
        Rect best = null;
        for (Rect r : remaining) {
            int width = (int)Math.round(r.w);
            if (width <= capacity) {
                if (best == null ||
                    width > Math.round(best.w) ||
                    (width == Math.round(best.w) && r.h > best.h) ||
                    (width == Math.round(best.w) && Math.abs(r.h - best.h) <= 1e-9 && r.id < best.id)) {
                    best = r;
                }
            }
        }
        return best;
    }

    static int chooseLevelMatchStart(Segment seg, int width, double[] skyline) {
        int left = seg.start;
        int right = seg.end - width + 1;
        if (right < left) return -1;

        double leftAdj = left > 0 ? skyline[left - 1] : Double.POSITIVE_INFINITY;
        double rightAdj = seg.end + 1 < skyline.length ? skyline[seg.end + 1] : Double.POSITIVE_INFINITY;

        if (rightAdj > leftAdj + 1e-9) return right;
        return left;
    }

    static double segmentBaseHeight(double[] skyline, int start, int width) {
        double base = 0;
        for (int i = start; i < start + width; i++) base = Math.max(base, skyline[i]);
        return base;
    }

    // ════════════════════════════════════════════════════════════
    //  1. NFDH – Next Fit Decreasing Height
    // ════════════════════════════════════════════════════════════
    static Result nfdh(List<Rect> input, double W) {
        Result res = new Result("NFDH");
        long t = System.nanoTime();
        List<Rect> items = byHeightDesc(copy(input));
        List<Rect> placed = new ArrayList<>();
        Level cur = null;
        for (Rect r : items) {
            if (cur == null || !cur.fits(r)) {
                double b = (cur==null) ? 0 : cur.top();
                cur = new Level(b, W);
            }
            cur.place(r); placed.add(r);
        }
        res.height = maxH(placed);
        res.timeNs = System.nanoTime() - t;
        return res;
    }

    // ════════════════════════════════════════════════════════════
    //  2. FFDH – First Fit Decreasing Height
    // ════════════════════════════════════════════════════════════
    static Result ffdh(List<Rect> input, double W) {
        Result res = new Result("FFDH");
        long t = System.nanoTime();
        List<Rect> items = byHeightDesc(copy(input));
        List<Rect> placed = new ArrayList<>();
        List<Level> lvs = new ArrayList<>();
        for (Rect r : items) {
            boolean ok = false;
            for (Level lv : lvs) { if(lv.fits(r)){ lv.place(r); ok=true; break; } }
            if (!ok) {
                double b = lvs.isEmpty() ? 0 : lvs.get(lvs.size()-1).top();
                Level lv = new Level(b,W); lv.place(r); lvs.add(lv);
            }
            placed.add(r);
        }
        res.height = maxH(placed);
        res.timeNs = System.nanoTime() - t;
        return res;
    }

    // ════════════════════════════════════════════════════════════
    //  3. BFDH – Best Fit Decreasing Height
    // ════════════════════════════════════════════════════════════
    static Result bfdh(List<Rect> input, double W) {
        Result res = new Result("BFDH");
        long t = System.nanoTime();
        List<Rect> items = byHeightDesc(copy(input));
        List<Rect> placed = new ArrayList<>();
        List<Level> lvs = new ArrayList<>();
        for (Rect r : items) {
            Level best = null; double minRem = Double.MAX_VALUE;
            for (Level lv : lvs) {
                if (lv.fits(r)) { double rem=lv.remaining()-r.w; if(rem<minRem){minRem=rem;best=lv;} }
            }
            if (best != null) best.place(r);
            else {
                double b = lvs.isEmpty() ? 0 : lvs.get(lvs.size()-1).top();
                Level lv = new Level(b,W); lv.place(r); lvs.add(lv);
            }
            placed.add(r);
        }
        res.height = maxH(placed);
        res.timeNs = System.nanoTime() - t;
        return res;
    }

    // ════════════════════════════════════════════════════════════
    //  4. BL – Bottom-Left
    // ════════════════════════════════════════════════════════════
    static Result bl(List<Rect> input, double W) {
        Result res = new Result("BL");
        long t = System.nanoTime();
        List<Rect> items = copy(input);
        items.sort((a,b)->Double.compare(b.w*b.h, a.w*a.h));
        List<Rect> placed = new ArrayList<>();
        for (Rect r : items) {
            double bestX=0, bestY=Double.MAX_VALUE;
            Set<Double> xs = new TreeSet<>();
            xs.add(0.0);
            for (Rect p : placed) { double rx=p.x+p.w; if(rx+r.w<=W+1e-9) xs.add(rx); }
            for (double cx : xs) {
                if (cx+r.w > W+1e-9) continue;
                double cy=0; boolean settled;
                do {
                    settled=true;
                    for (Rect p : placed) {
                        if (cx<p.x+p.w && cx+r.w>p.x && cy<p.y+p.h && cy+r.h>p.y) {
                            cy=p.y+p.h; settled=false; break;
                        }
                    }
                } while (!settled);
                if (cy<bestY-1e-9 || (Math.abs(cy-bestY)<1e-9 && cx<bestX)) { bestY=cy; bestX=cx; }
            }
            r.x=bestX; r.y=bestY; placed.add(r);
        }
        res.height = maxH(placed);
        res.timeNs = System.nanoTime() - t;
        return res;
    }

    // ════════════════════════════════════════════════════════════
    //  5. RF – Reverse-Fit
    // ════════════════════════════════════════════════════════════
    static Result rf(List<Rect> input, double W) {
        Result res = new Result("RF");
        long t = System.nanoTime();
        List<Rect> items = copy(input);
        for (Rect r : items) r.w /= W;   // normalise

        List<Rect> wide=new ArrayList<>(), narrow=new ArrayList<>();
        for (Rect r : items) { if(r.w>0.5) wide.add(r); else narrow.add(r); }

        List<Rect> placed = new ArrayList<>();
        double H0=0;
        for (Rect r : wide) { r.x=0; r.y=H0; H0+=r.h; placed.add(r); }

        narrow.sort((a,b)->Double.compare(b.h,a.h));
        double curY=H0; int idx=0;

        while (idx < narrow.size()) {
            // Forward level
            double xF=0, fwdH=0;
            List<Rect> fwdItems=new ArrayList<>();
            while (idx<narrow.size() && xF+narrow.get(idx).w<=1.0+1e-9) {
                Rect r=narrow.get(idx++); r.x=xF; r.y=curY;
                xF+=r.w; fwdH=Math.max(fwdH,r.h); fwdItems.add(r); placed.add(r);
            }
            if (fwdItems.isEmpty()) break;
            double fwdTop=curY+fwdH;

            // Reverse level
            double revW=0; List<Rect> revItems=new ArrayList<>();
            while (idx<narrow.size() && revW<0.5) { revW+=narrow.get(idx).w; revItems.add(narrow.get(idx++)); }

            if (!revItems.isEmpty()) {
                // Pass 1: compute x positions right-to-left
                double[] revX = new double[revItems.size()];
                double xR = 1.0;
                for (int i = revItems.size()-1; i >= 0; i--) { xR -= revItems.get(i).w; revX[i] = xR; }
                // Pass 2: floor >= fwdTop (prevents overlapping the forward level)
                double floor = fwdTop;
                for (int i = 0; i < revItems.size(); i++) {
                    double rx=revX[i], rw=revItems.get(i).w;
                    for (Rect p:placed) { if(p.x+p.w>rx+1e-9&&p.x<rx+rw-1e-9) floor=Math.max(floor,p.y+p.h); }
                }
                // Pass 3: place
                double revH=0;
                for (int i=0; i<revItems.size(); i++) {
                    Rect r=revItems.get(i); r.x=revX[i]; r.y=floor; revH=Math.max(revH,r.h); placed.add(r);
                }
                curY=floor+revH;
            } else curY=fwdTop;
        }

        for (Rect r : placed) { r.x*=W; r.w*=W; }
        res.height = maxH(placed);
        res.timeNs = System.nanoTime() - t;
        return res;
    }

    // ════════════════════════════════════════════════════════════
    //  6. Steinberg's Algorithm (M)
    // ════════════════════════════════════════════════════════════
    static Result steinberg(List<Rect> input, double W) {
        Result res = new Result("Steinberg");
        long t = System.nanoTime();
        List<Rect> items = copy(input);
        double totalA=0, mxW=0, mxH=0;
        for (Rect r:items){totalA+=r.w*r.h; mxW=Math.max(mxW,r.w); mxH=Math.max(mxH,r.h);}
        double H=Math.max(mxH, 2.0*totalA/W);
        List<Rect> placed=new ArrayList<>();
        steinPack(items, 0, 0, W, H, placed);
        res.height = maxH(placed);
        res.timeNs = System.nanoTime() - t;
        return res;
    }

    static void steinPack(List<Rect> items, double x0, double y0, double W, double H, List<Rect> placed) {
        if (items.isEmpty()) return;
        if (items.size()==1) { Rect r=items.get(0); r.x=x0; r.y=y0; placed.add(r); return; }
        double tA=0,mxW=0,mxH=0;
        for(Rect r:items){tA+=r.w*r.h;mxW=Math.max(mxW,r.w);mxH=Math.max(mxH,r.h);}

        if (mxW>W/2.0) {
            Rect big=items.stream().max(Comparator.comparingDouble(r->r.w)).get();
            big.x=x0; big.y=y0; placed.add(big);
            List<Rect> rest=new ArrayList<>(items); rest.remove(big);
            if (!rest.isEmpty()) { double rH=H-big.h; if(rH>1e-9) steinPack(rest,x0,y0+big.h,W,rH,placed); else nfdhFall(rest,x0,y0+big.h,W,placed); }
            return;
        }
        if (mxH>H/2.0) {
            List<Rect> tall=new ArrayList<>(), rest=new ArrayList<>();
            for(Rect r:items){if(r.h>H/2.0)tall.add(r);else rest.add(r);}
            double xC=x0, tH=0;
            for(Rect r:tall){r.x=xC;r.y=y0;xC+=r.w;tH=Math.max(tH,r.h);placed.add(r);}
            if (!rest.isEmpty()){
                if (W-(xC-x0)>=rest.stream().mapToDouble(r->r.w).max().orElse(0)) steinPack(rest,xC,y0,W-(xC-x0),H,placed);
                else if (H-tH>1e-9) steinPack(rest,x0,y0+tH,W,H-tH,placed);
                else nfdhFall(rest,x0,y0+tH,W,placed);
            }
            return;
        }
        items.sort((a,b)->Double.compare(b.h,a.h));
        double H1=Math.max(items.get(0).h, H/2.0);
        double accA=0; int si=0;
        for(int i=0;i<items.size();i++){accA+=items.get(i).w*items.get(i).h; if(accA>=tA/2.0){si=i+1;break;}}
        if(si<=0)si=1; if(si>=items.size())si=items.size()-1;
        steinPack(new ArrayList<>(items.subList(0,si)),  x0, y0,     W, H1,    placed);
        steinPack(new ArrayList<>(items.subList(si,items.size())), x0, y0+H1, W, H-H1, placed);
    }

    static void nfdhFall(List<Rect> items, double x0, double y0, double W, List<Rect> placed) {
        items.sort((a,b)->Double.compare(b.h,a.h));
        double xC=x0,yC=y0,lH=0;
        for(Rect r:items){ if(xC+r.w>x0+W+1e-9){yC+=lH;xC=x0;lH=0;} r.x=xC;r.y=yC;xC+=r.w;lH=Math.max(lH,r.h);placed.add(r);}
    }

    // ════════════════════════════════════════════════════════════
    //  7. SF – Split-Fit
    // ════════════════════════════════════════════════════════════
    static Result sf(List<Rect> input, double W) {
        Result res = new Result("SF");
        long t = System.nanoTime();
        List<Rect> items = copy(input);
        List<Rect> L1=new ArrayList<>(), L2=new ArrayList<>();
        for(Rect r:items){ if(r.w>W/2.0)L1.add(r); else L2.add(r); }

        // FFDH on L1
        List<Level> l1Lvs = ffdhLevels(L1, 0, W);
        List<Rect> placed = new ArrayList<>();
        for(Level lv:l1Lvs) for(Rect r:lv.items) placed.add(r);

        // Rearrange L1 levels: wide (>2W/3) below, medium above
        l1Lvs.sort((a,b)->Double.compare(b.maxItemW(),a.maxItemW()));
        double yB=0; double rStartY=0; boolean medFound=false;
        for(Level lv:l1Lvs){
            double shift=yB-lv.baseline; lv.baseline=yB;
            for(Rect r:lv.items) r.y+=shift;
            if(!medFound&&lv.maxItemW()<=2.0*W/3.0){rStartY=yB;medFound=true;}
            yB+=lv.height;
        }
        double l1Top=yB;
        double Rx=2.0*W/3.0, Rw=W/3.0;

        // Pack L2
        L2.sort((a,b)->Double.compare(b.h,a.h));
        List<Level> rLvs=new ArrayList<>(), abvLvs=new ArrayList<>();

        for(Rect r:L2){
            boolean pk=false;
            if(r.w<=Rw+1e-9){
                for(Level lv:rLvs){ if(lv.fits(r)&&lv.top()<=l1Top+1e-9){ double ox=r.x; lv.place(r); r.x+=Rx; placed.add(r); pk=true; break;} }
                if(!pk){
                    double b=rLvs.isEmpty()?rStartY:rLvs.get(rLvs.size()-1).top();
                    if(b+r.h<=l1Top+1e-9){ Level lv=new Level(b,Rw); lv.place(r); r.x+=Rx; rLvs.add(lv); placed.add(r); pk=true; }
                }
            }
            if(!pk){
                boolean fa=false;
                for(Level lv:abvLvs){ if(lv.fits(r)){lv.place(r);placed.add(r);fa=true;break;} }
                if(!fa){ double b=abvLvs.isEmpty()?l1Top:abvLvs.get(abvLvs.size()-1).top(); Level lv=new Level(b,W);lv.place(r);abvLvs.add(lv);placed.add(r); }
            }
        }
        res.height = maxH(placed);
        res.timeNs = System.nanoTime() - t;
        return res;
    }

    // ════════════════════════════════════════════════════════════
    //  8. Sleator's Algorithm
    // ════════════════════════════════════════════════════════════
    static double baseLine(List<Rect> placed, double x1, double x2) {
        double mT=0;
        for(Rect r:placed){ if(r.x+r.w>x1+1e-9&&r.x<x2-1e-9) mT=Math.max(mT,r.y+r.h); }
        return mT;
    }

    static Result sleator(List<Rect> input, double W) {
        Result res = new Result("Sleator");
        long t = System.nanoTime();
        List<Rect> items = copy(input);
        double half=W/2.0;
        List<Rect> wide=new ArrayList<>(), rest=new ArrayList<>();
        for(Rect r:items){ if(r.w>half)wide.add(r);else rest.add(r); }
        List<Rect> placed=new ArrayList<>();
        double h0=0;
        for(Rect r:wide){r.x=0;r.y=h0;h0+=r.h;placed.add(r);}
        rest.sort((a,b)->Double.compare(b.h,a.h));
        int idx=0;
        // First level L→R
        double xC=0,fH=0;
        while(idx<rest.size()&&xC+rest.get(idx).w<=W+1e-9){
            Rect r=rest.get(idx++);r.x=xC;r.y=h0;xC+=r.w;fH=Math.max(fH,r.h);placed.add(r);
        }
        double lB=baseLine(placed,0,half), rB=baseLine(placed,half,W);
        while(idx<rest.size()){
            boolean useL=lB<=rB;
            double bX=useL?0:half, bY=useL?lB:rB;
            double xP=bX,lH=0; boolean any=false;
            while(idx<rest.size()&&xP+rest.get(idx).w<=bX+half+1e-9){
                Rect r=rest.get(idx++);r.x=xP;r.y=bY;xP+=r.w;lH=Math.max(lH,r.h);placed.add(r);any=true;
            }
            if(!any){
                Rect r=rest.get(idx++); double fb=Math.max(lB,rB); r.x=0;r.y=fb;placed.add(r);
                lB=fb+r.h; rB=fb+r.h;
            } else {
                lB=baseLine(placed,0,half); rB=baseLine(placed,half,W);
            }
        }
        res.height=maxH(placed);
        res.timeNs=System.nanoTime()-t;
        return res;
    }

    // ════════════════════════════════════════════════════════════
    //  9. UD – Baker's Up-Down
    // ════════════════════════════════════════════════════════════
    static Result ud(List<Rect> input, double W) {
        Result res = new Result("UD");
        long t = System.nanoTime();
        List<Rect> items = copy(input);
        for(Rect r:items) r.w/=W;  // normalise
        items.sort((a,b)->Double.compare(b.w,a.w));

        List<Rect> g1=new ArrayList<>(),g2=new ArrayList<>(),
                   g3=new ArrayList<>(),g4=new ArrayList<>(),g5=new ArrayList<>();
        for(Rect r:items){
            if(r.w>0.5)g1.add(r);
            else if(r.w>1.0/3.0)g2.add(r);
            else if(r.w>0.25)g3.add(r);
            else if(r.w>0.2)g4.add(r);
            else g5.add(r);
        }

        List<Rect> placed=new ArrayList<>();
        List<Level> r1Lvs=ffdhLevels(g1,0,1.0);
        for(Level lv:r1Lvs)for(Rect r:lv.items)placed.add(r);
        double h1=r1Lvs.isEmpty()?0:r1Lvs.get(r1Lvs.size()-1).top();

        // G2 → gaps in R1 then above h1
        g2.sort((a,b)->Double.compare(b.h,a.h));
        List<Rect> g2Ov=new ArrayList<>();
        for(Rect r:g2){
            boolean pk=false;
            for(Level lv:r1Lvs){ if(r.w<=lv.remaining()+1e-9&&r.h<=lv.height+1e-9){ r.x=lv.usedW;r.y=lv.baseline;lv.usedW+=r.w;placed.add(r);pk=true;break; } }
            if(!pk)g2Ov.add(r);
        }
        List<Level> g2Lvs=ffdhLevels(g2Ov,h1,1.0);
        for(Level lv:g2Lvs)for(Rect r:lv.items)placed.add(r);
        double h2=g2Lvs.isEmpty()?h1:g2Lvs.get(g2Lvs.size()-1).top();

        List<Level> g3Lvs=ffdhLevels(g3,h2,1.0);
        for(Level lv:g3Lvs)for(Rect r:lv.items)placed.add(r);
        double h3=g3Lvs.isEmpty()?h2:g3Lvs.get(g3Lvs.size()-1).top();

        List<Level> g4Lvs=ffdhLevels(g4,h3,1.0);
        for(Level lv:g4Lvs)for(Rect r:lv.items)placed.add(r);
        double h4=g4Lvs.isEmpty()?h3:g4Lvs.get(g4Lvs.size()-1).top();

        // G5 → fill gaps then R5 via NFDH
        g5.sort((a,b)->Double.compare(b.h,a.h));
        List<Level> allLvs=new ArrayList<>();
        allLvs.addAll(r1Lvs);allLvs.addAll(g2Lvs);allLvs.addAll(g3Lvs);allLvs.addAll(g4Lvs);
        List<Rect> g5Ov=new ArrayList<>();
        for(Rect r:g5){
            boolean pk=false;
            for(Level lv:allLvs){ if(r.w<=lv.remaining()+1e-9&&r.h<=lv.height+1e-9){ r.x=lv.usedW;r.y=lv.baseline;lv.usedW+=r.w;placed.add(r);pk=true;break; } }
            if(!pk)g5Ov.add(r);
        }
        List<Level> g5Lvs=ffdhLevels(g5Ov,h4,1.0);
        for(Level lv:g5Lvs)for(Rect r:lv.items)placed.add(r);

        for(Rect r:placed){r.x*=W;r.w*=W;}
        res.height=maxH(placed);
        res.timeNs=System.nanoTime()-t;
        return res;
    }

    // ════════════════════════════════════════════════════════════
    //  10. LevelMatch – skyline-based lowest-level matching
    // ════════════════════════════════════════════════════════════
    static Result LevelMatch(List<Rect> input, double W) {
        Result res = new Result("LevelMatch");
        long t = System.nanoTime();

        int stripWidth = (int)Math.round(W);
        List<Rect> remaining = copy(input);
        remaining.sort((a, b) -> {
            int cmpW = Integer.compare((int)Math.round(b.w), (int)Math.round(a.w));
            if (cmpW != 0) return cmpW;
            int cmpH = Double.compare(b.h, a.h);
            if (cmpH != 0) return cmpH;
            return Integer.compare(a.id, b.id);
        });

        List<Rect> placed = new ArrayList<>();
        double[] skyline = new double[stripWidth];
        boolean[] reserved = new boolean[stripWidth];

        while (!remaining.isEmpty()) {
            Segment lowest = findLowestSegment(skyline, reserved);
            if (lowest == null) {
                Arrays.fill(reserved, false);
                lowest = findLowestSegment(skyline, reserved);
                if (lowest == null) break;
            }

            Segment candidate = mergeAdjacentReserved(lowest, reserved);
            Rect choice = chooseLevelMatchRect(remaining, candidate.length());

            if (choice == null) {
                for (int x = lowest.start; x <= lowest.end; x++) reserved[x] = true;
                continue;
            }

            int width = (int)Math.round(choice.w);
            int start = chooseLevelMatchStart(candidate, width, skyline);
            if (start < 0) {
                for (int x = lowest.start; x <= lowest.end; x++) reserved[x] = true;
                continue;
            }

            double base = segmentBaseHeight(skyline, start, width);
            Rect placedRect = choice.copy();
            placedRect.x = start;
            placedRect.y = base;
            placed.add(placedRect);

            for (int x = start; x < start + width; x++) {
                skyline[x] = base + choice.h;
                reserved[x] = false;
            }

            remaining.remove(choice);
        }

        res.height = maxH(placed);
        res.timeNs = System.nanoTime() - t;
        return res;
    }

    // ════════════════════════════════════════════════════════════
    //  Dataset generation
    // ════════════════════════════════════════════════════════════
    static List<DatasetCase> loadDatasetCases(Path csvPath) throws IOException {
        Map<String, DatasetCase> grouped = new LinkedHashMap<>();

        try (BufferedReader reader = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            if (line == null) return new ArrayList<>();

            int rectId = 1;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) continue;

                String[] parts = line.split(",");
                if (parts.length < 5) continue;

                String sheet = parts[0].trim();
                String instance = parts[1].trim();
                double stripWidth = Double.parseDouble(parts[2].trim());
                double width = Double.parseDouble(parts[3].trim());
                double height = Double.parseDouble(parts[4].trim());

                String key = sheet + "::" + instance;
                DatasetCase data = grouped.computeIfAbsent(
                    key,
                    k -> new DatasetCase(sheet, instance, stripWidth)
                );
                data.items.add(new Rect(rectId++, width, height));
            }
        }

        return new ArrayList<>(grouped.values());
    }

    static Path ensureCsvFromWorkbook(Path inputPath) throws IOException, InterruptedException {
        String lowerName = inputPath.getFileName().toString().toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".csv")) {
            return inputPath;
        }

        if (!lowerName.endsWith(".xls") && !lowerName.endsWith(".xlsx")) {
            throw new IOException("Unsupported input file: " + inputPath);
        }

        Path scriptPath = Paths.get("export_csv.ps1").toAbsolutePath();
        if (!Files.exists(scriptPath)) {
            throw new IOException("Converter script not found: " + scriptPath);
        }

        Path outputCsv = DEFAULT_DATASET_CSV.toAbsolutePath();
        ProcessBuilder pb = new ProcessBuilder(
            "powershell",
            "-ExecutionPolicy", "Bypass",
            "-File", scriptPath.toString(),
            "-WorkbookPath", inputPath.toAbsolutePath().toString(),
            "-OutputCsvPath", outputCsv.toString()
        );
        pb.directory(Paths.get(".").toAbsolutePath().normalize().toFile());
        pb.redirectErrorStream(true);

        Process process = pb.start();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append(System.lineSeparator());
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0 || !Files.exists(outputCsv)) {
            throw new IOException("Excel to CSV conversion failed.\n" + output);
        }

        return outputCsv;
    }

    static String normalizeAlgorithmName(String algorithmName) {
        return algorithmName.trim().toUpperCase(Locale.ROOT).replace("-", "");
    }

    static LinkedHashMap<String, AlgorithmRunner> algorithmMap() {
        LinkedHashMap<String, AlgorithmRunner> algorithms = new LinkedHashMap<>();
        algorithms.put("NFDH", DatasetRunner::nfdh);
        algorithms.put("FFDH", DatasetRunner::ffdh);
        algorithms.put("BFDH", DatasetRunner::bfdh);
        algorithms.put("BL", DatasetRunner::bl);
        algorithms.put("RF", DatasetRunner::rf);
        algorithms.put("STEINBERG", DatasetRunner::steinberg);
        algorithms.put("SF", DatasetRunner::sf);
        algorithms.put("SLEATOR", DatasetRunner::sleator);
        algorithms.put("UD", DatasetRunner::ud);
        algorithms.put("LevelMatch", DatasetRunner::LevelMatch);
        return algorithms;
    }

    static Result[] runSelectedAlgorithms(List<Rect> items, double W, String selectedAlgorithm) {
        LinkedHashMap<String, AlgorithmRunner> algorithms = algorithmMap();
        if (selectedAlgorithm == null) {
            List<Result> results = new ArrayList<>();
            for (AlgorithmRunner runner : algorithms.values()) {
                results.add(runner.run(items, W));
            }
            return results.toArray(new Result[0]);
        }

        AlgorithmRunner runner = algorithms.get(normalizeAlgorithmName(selectedAlgorithm));
        if (runner == null) {
            throw new IllegalArgumentException(
                "Unknown algorithm: " + selectedAlgorithm +
                ". Valid values: " + String.join(", ", algorithms.keySet())
            );
        }
        return new Result[] { runner.run(items, W) };
    }

    // ════════════════════════════════════════════════════════════
    //  Print Table
    // ════════════════════════════════════════════════════════════
    static void printTable(String label, List<Rect> items, double W, String selectedAlgorithm) {
        System.out.println();
        System.out.println("=".repeat(68));
        System.out.println("  Dataset : " + label);
        System.out.println("  Items   : " + items.size() + "   Strip Width: " + (int)W);
        System.out.println("  Mode    : " + (selectedAlgorithm == null ? "All algorithms" : selectedAlgorithm.toUpperCase(Locale.ROOT)));
        double totalArea = 0;
        for (Rect r : items) totalArea += r.w * r.h;
        double optLB = totalArea / W;
        System.out.printf("  Area LB : %.2f  (OPT >= %.2f)%n", optLB, optLB);
        System.out.println("=".repeat(68));
        System.out.printf("%-14s %10s %10s %10s %12s%n",
                "Algorithm", "Height", "OPT(LB)", "Ratio", "Time(us)");
        System.out.println("-".repeat(68));

        Result[] results = runSelectedAlgorithms(items, W, selectedAlgorithm);

        for (Result r : results) {
            double ratio = r.height / optLB;
            System.out.printf("%-14s %10.2f %10.2f %10.2f %12.1f%n",
                    r.name, r.height, optLB, ratio, r.timeNs/1000.0);
        }
        System.out.println("=".repeat(68));
    }

    static void printUsage() {
        System.out.println("Usage:");
        System.out.println("  java DatasetRunner");
        System.out.println("  java DatasetRunner <dataset.csv>");
        System.out.println("  java DatasetRunner <dataset.xls|dataset.xlsx>");
        System.out.println("  java DatasetRunner <dataset-file> <algorithm>");
        System.out.println();
        System.out.println("If no argument is passed, the program will use dataset.csv.");
        System.out.println("If dataset.csv is missing, it will try test_data_2Dstrip.xls.");
        System.out.println("Valid algorithms: NFDH, FFDH, BFDH, BL, RF, Steinberg, SF, Sleator, UD, LevelMatch");
    }

    // ════════════════════════════════════════════════════════════
    //  Main
    // ════════════════════════════════════════════════════════════
    public static void main(String[] args) {
        if (args.length > 0 && ("-h".equals(args[0]) || "--help".equals(args[0]))) {
            printUsage();
            return;
        }

        Path inputPath = args.length > 0
            ? Paths.get(args[0])
            : (Files.exists(DEFAULT_DATASET_CSV) ? DEFAULT_DATASET_CSV : DEFAULT_WORKBOOK);
        String selectedAlgorithm = args.length > 1 ? args[1] : null;

        try {
            Path csvPath = ensureCsvFromWorkbook(inputPath.toAbsolutePath());
            List<DatasetCase> datasets = loadDatasetCases(csvPath);

            if (datasets.isEmpty()) {
                System.out.println("No dataset rows found in " + csvPath.toAbsolutePath());
                return;
            }

            System.out.println();
            System.out.println("*".repeat(68));
            System.out.println("*  2D STRIP PACKING — 10 ALGORITHMS INCLUDING LevelMatch   *");
            System.out.println("*".repeat(68));
            System.out.println("Input file : " + inputPath.toAbsolutePath());
            System.out.println("CSV source : " + csvPath.toAbsolutePath());
            System.out.println("Instances  : " + datasets.size());
            System.out.println("Algorithm  : " + (selectedAlgorithm == null ? "ALL" : selectedAlgorithm.toUpperCase(Locale.ROOT)));

            for (DatasetCase dataset : datasets) {
                printTable(dataset.label(), dataset.items, dataset.stripWidth, selectedAlgorithm);
            }

            System.out.println();
            System.out.println("  Approximation Guarantees (theoretical):");
            System.out.println("  NFDH     : <= 2*OPT + H_max");
            System.out.println("  FFDH     : <= (17/10)*OPT + H_max");
            System.out.println("  BFDH     : <= (17/10)*OPT + H_max  (tight)");
            System.out.println("  BL       : no known ratio, empirically best");
            System.out.println("  RF       : <= 2*OPT");
            System.out.println("  Steinberg: <= 2*OPT");
            System.out.println("  SF       : <= (3/2)*OPT + 2  (asymptotic 3/2 tight)");
            System.out.println("  Sleator  : <= 2.5*OPT  (tight)");
            System.out.println("  UD       : <= (5/4)*OPT + (53/8)*H_max  (5/4 tight)");
            System.out.println("  LevelMatch: heuristic skyline adaptation for load balancing");
            System.out.println();
        } catch (Exception e) {
            System.err.println("Failed to analyze dataset: " + e.getMessage());
            e.printStackTrace(System.err);
        }
    }
}
