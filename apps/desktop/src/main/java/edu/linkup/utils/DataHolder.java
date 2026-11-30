package edu.linkup.utils;

import edu.linkup.model.User;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public class DataHolder {
    public static CompletableFuture<List<User>> usersFuture;
    public static CompletableFuture<Set<String>> chatsFuture;

    public static void clear() {
        usersFuture = null;
        chatsFuture = null;
    }
}