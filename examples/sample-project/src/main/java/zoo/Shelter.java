package zoo;

/** Methods whose parameter types wildj can generalize, and one it can't. */
public class Shelter {

    /** Reads animals from a source: any Source of Animal or of a subclass would do. */
    public static int count(Source<Animal> animals) {
        int n = 0;
        while (animals.hasNext()) {
            animals.next();
            n++;
        }
        return n;
    }

    /** Puts a cat into a sink: any Sink of Cat or of a superclass would do. */
    public static void adopt(Sink<Cat> home, Cat cat) {
        home.put(cat);
    }

    /** Moves every cat from one place to another. */
    public static void move(Source<Cat> from, Sink<Cat> to) {
        while (from.hasNext()) {
            to.put(from.next());
        }
    }

    /** Box is invariant: Box<Animal> stays as it is. */
    public static Animal swap(Box<Animal> box, Animal replacement) {
        Animal old = box.get();
        box.set(replacement);
        return old;
    }
}
