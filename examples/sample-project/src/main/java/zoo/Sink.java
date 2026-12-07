package zoo;

/** Consumes values: its type parameter appears only in parameter types, so it is contravariant. */
public interface Sink<T> {
    void put(T value);
}
