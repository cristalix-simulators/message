package dev.matswuuu.message;

public interface PayloadListener<T> {

    Class<T> getPayloadType();

    String getChannel();

    void onReceived(T payload);

}
