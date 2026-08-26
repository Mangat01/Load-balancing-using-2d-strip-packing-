import java.util.ArrayList;
import java.util.List;

class Rectangle {
    int width;
    int height;

    public Rectangle(int width, int height){
        this.width = width;
        this.height = height;

    }
}

class Level {
    int remwid;
    int height;
    List<Rectangle> rectangles;
    
    public Level(int stripw){
        this.remwid =  stripw;
        this.height = 0;
        this.rectangles = new ArrayList<>();
    }
    public boolean canfit(Rectangle r) {
        return r.width <= remwid;
    }

    public void addr(Rectangle r) {
        rectangles.add(r);
        remwid -= r.width;
        height = Math.max(height, r.height);
    }
    
}

public class ffdh{
    static int stripw = 20;
    public static void main(String[] args) {
        
        List<Rectangle> rectangles = new ArrayList<>();

        rectangles.add(new Rectangle(12,10));
        rectangles.add(new Rectangle(8,9));
        rectangles.add(new Rectangle(10,8));
        rectangles.add(new Rectangle(9,7));
        
        rectangles.add(new Rectangle(5,6));
        rectangles.add(new Rectangle(4,5));
        rectangles.add(new Rectangle(6,4));
        rectangles.add(new Rectangle(7,3));

        rectangles.sort((a,b) -> b.height - a.height);

        List<Level> levels = new ArrayList();

        for(Rectangle r : rectangles){
            boolean placed = false;

            for(Level l : levels){
                if(l.canfit(r)){
                    l.addr(r);
                    placed = true;
                    break;
                }
            }
            if(!placed){
                Level newl = new Level(stripw);
                newl.addr(r);
                levels.add(newl);
            }
        }
        int totalh = 0;
        for(Level l : levels){
            totalh += l.height;
        }
        System.out.println("Strip Width : "+ stripw);
        System.out.println("Number of levels: "+ levels.size());
        System.out.println("total height: "+ totalh);
    }
}