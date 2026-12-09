package dev.bs2mc.data;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A Ruby object read from a .rvdata2 file: its class name (e.g. {@code RPG::Enemy}) and its fields
 * (instance variables, without the leading '@'). The getters return a default when a field is missing.
 */
public final class RObject {
    public final String className;
    public final Map<String, Object> fields = new LinkedHashMap<>();

    public RObject(String className) {
        this.className = className;
    }

    public Object get(String name) {
        return fields.get(name);
    }

    public int i(String name) {
        return fields.get(name) instanceof Number n ? n.intValue() : 0;
    }

    public double d(String name) {
        return fields.get(name) instanceof Number n ? n.doubleValue() : 0.0;
    }

    public boolean b(String name) {
        return Boolean.TRUE.equals(fields.get(name));
    }

    public String s(String name) {
        Object v = fields.get(name);
        return v instanceof String s ? s : "";
    }

    public RObject o(String name) {
        return fields.get(name) instanceof RObject o ? o : null;
    }

    @SuppressWarnings("unchecked")
    public List<Object> list(String name) {
        return fields.get(name) instanceof List<?> l ? (List<Object>) l : List.of();
    }

    @SuppressWarnings("unchecked")
    public Map<Object, Object> map(String name) {
        return fields.get(name) instanceof Map<?, ?> m ? (Map<Object, Object>) m : Map.of();
    }

    public RTable table(String name) {
        return fields.get(name) instanceof RTable t ? t : null;
    }

    @Override
    public String toString() {
        return className + fields.keySet();
    }
}
