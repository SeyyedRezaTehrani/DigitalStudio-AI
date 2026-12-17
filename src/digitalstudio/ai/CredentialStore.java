package digitalstudio.ai;
import com.intellij.ide.passwordSafe.PasswordSafe;
import com.intellij.credentialStore.CredentialAttributes;
import com.intellij.credentialStore.Credentials;
final class CredentialStore {
 private static CredentialAttributes attributes(String id, String url) {
  return new CredentialAttributes("DigitalStudio AI:"+id+":"+url, "api-key", CredentialStore.class, false);
 }
 static String read(String id,String url) {
  Credentials c=PasswordSafe.getInstance().get(attributes(id,url));
  return c==null || c.getPasswordAsString()==null ? "" : c.getPasswordAsString();
 }
 static void write(String id,String url,String key) {
  PasswordSafe.getInstance().set(attributes(id,url), key.isEmpty()?null:new Credentials("api-key",key));
 }
}
