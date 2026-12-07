package zoo;

/** Produces values: its type parameter appears only in return types, so it is covariant. */
public interface Source<T> {
    boolean hasNext();

    T next();
}
