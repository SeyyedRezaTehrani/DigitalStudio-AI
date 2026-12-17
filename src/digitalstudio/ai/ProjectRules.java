package digitalstudio.ai;
import com.intellij.openapi.project.Project;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
final class ProjectRules {
 static String read(Project project) throws IOException {
  if(project==null || project.getBasePath()==null) return "";
  return readRoot(Paths.get(project.getBasePath()));
 }
 static String readRoot(Path base) throws IOException {
  Path root=base.toRealPath();
  Path file=root.resolve(".digitalstudio-ai.md");
  if(!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) return "";
  if(!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Project rules must be a regular file, not a link.");
  try(InputStream in=Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
   byte[] b=new byte[4096]; int n;
   while((n=in.read(b))!=-1) { if(out.size()+n>32768) throw new IOException("Project rules exceed 32 KiB."); out.write(b,0,n); }
   return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString();
  }
 }
}
