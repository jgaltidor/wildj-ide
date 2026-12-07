import java.util.Iterator;
import java.util.List;

class Min<X> {
    List<X> elems;

    static <T> Iterator<? extends T> id(Iterator<? extends T> itr) { return itr; }

    Iterator<? extends X> twice() {
        return id(id(elems.iterator()));
    }
}
