package com.linkup.linkupmobile.utils;

public interface Callback<T> {
    void onResult(T result);
    void onError(Throwable error);
}