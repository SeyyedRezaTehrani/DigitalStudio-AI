package digitalstudio.ai;
import java.net.HttpURLConnection;
import java.util.concurrent.CancellationException;
final class StreamingRequest {
 private volatile boolean cancelled;
 private HttpURLConnection connection;
 synchronized void attach(HttpURLConnection c) { check(); connection=c; }
 synchronized void detach(HttpURLConnection c) { if(connection==c) connection=null; }
 void check() { if(cancelled || Thread.currentThread().isInterrupted()) throw new CancellationException(); }
 boolean cancelled() { return cancelled; }
 void stop() {
  HttpURLConnection c;
  synchronized(this) { cancelled=true; c=connection; }
  if(c!=null) { Thread t=new Thread(c::disconnect,"DigitalStudio AI disconnect"); t.setDaemon(true); t.start(); }
 }
}
