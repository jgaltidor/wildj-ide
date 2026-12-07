package zoo;

public class Main {
    public static void main(String[] args) {
        Box<Animal> box = new Box<>();
        box.set(new Cat("Tom"));
        Animal old = Shelter.swap(box, new Animal("Rex"));
        System.out.println(old.name() + " was replaced by " + box.get().name());
    }
}
