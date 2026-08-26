import java.util.ArrayList;
import java.util.List;

class Rectangle {
    int width, height;
    int x, y;

    public Rectangle(int width, int height) {
        this.width = width;
        this.height = height;
        this.x = 0;
        this.y = 0;
    }
}

public class BL {

    static int stripw = 20;

    static boolean overlaps(Rectangle a, Rectangle b) {
        return a.x < b.x + b.width &&
               a.x + a.width > b.x &&
               a.y < b.y + b.height &&
               a.y + a.height > b.y;
    }

    public static void main(String[] args) {

        List<Rectangle> rectangles = new ArrayList<>();

        rectangles.add(new Rectangle(12,10));
        rectangles.add(new Rectangle(8,9));
        rectangles.add(new Rectangle(10,8));
        rectangles.add(new Rectangle(9,7));
        rectangles.add(new Rectangle(6,4));
        rectangles.add(new Rectangle(5,6));
        rectangles.add(new Rectangle(4,5));       
        rectangles.add(new Rectangle(7,3));

        List<Rectangle> placed = new ArrayList<>();

        for (Rectangle r : rectangles) {

            int bestX = 0;
            int bestY = Integer.MAX_VALUE;

            for (int x = 0; x <= stripw - r.width; x++) {

                int y = 0;

                // Move rectangle down until collision
                boolean collision;
                do {
                    collision = false;
                    for (Rectangle p : placed) {
                        Rectangle temp = new Rectangle(r.width, r.height);
                        temp.x = x;
                        temp.y = y;

                        if (overlaps(temp, p)) {
                            y = p.y + p.height;
                            collision = true;
                            break;
                        }
                    }
                } while (collision);

                if (y < bestY) {
                    bestY = y;
                    bestX = x;
                }
            }

            r.x = bestX;
            r.y = bestY;
            placed.add(r);
        }

        int totalh = 0;
        for (Rectangle r : placed) {
            totalh = Math.max(totalh, r.y + r.height);
        }

        System.out.println("Strip Width: " + stripw);
        System.out.println("Total Height: " + totalh);
    }
}

