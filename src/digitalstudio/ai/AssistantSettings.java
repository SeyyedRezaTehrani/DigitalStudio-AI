package digitalstudio.ai;
import com.intellij.openapi.components.*;
import java.util.*;
@State(name="DigitalStudioAISettings", storages={@Storage("DigitalStudioAI.xml")})
public final class AssistantSettings implements PersistentStateComponent<AssistantSettings.Data> {
 public static class Profile {
  public String id = UUID.randomUUID().toString();
  public String name = "Default";
  public String url = "http://127.0.0.1:11434/v1";
  public String model = "";
  public boolean streaming = true;
 }
 public static class Data {
  public ArrayList<Profile> profiles = new ArrayList<>();
  public String active = "";
  public boolean rules = false;
 }
 private Data data = new Data();
 // All panels share this application service. Serialize credential mutations
 // across projects on the EDT, so two windows cannot delete the last profile.
 private boolean profileMutation;
 boolean beginProfileMutation() {
  if(profileMutation) return false;
  profileMutation=true; return true;
 }
 void endProfileMutation() { profileMutation=false; }
 public static AssistantSettings instance() { return ServiceManager.getService(AssistantSettings.class); }
 public Data getState() { return data; }
 public void loadState(Data state) { data = state; }
 public Profile active() {
  if(data.profiles.isEmpty()) data.profiles.add(new Profile());
  for(Profile p:data.profiles) if(p.id.equals(data.active)) return p;
  Profile p=data.profiles.get(0); data.active=p.id; return p;
 }
}
