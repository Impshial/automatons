import java.nio.file.*;
import guideme.libs.mdast.*;
import guideme.libs.mdx.*;
import guideme.libs.mdast.mdx.MdxMdastExtension;
import guideme.libs.mdast.gfm.GfmTableMdastExtension;
import guideme.libs.mdast.gfmstrikethrough.GfmStrikethroughMdastExtension;
import guideme.libs.micromark.extensions.YamlFrontmatterSyntax;
import guideme.libs.micromark.extensions.gfm.GfmTableSyntax;
import guideme.libs.micromark.extensions.gfmstrikethrough.GfmStrikethroughSyntax;

/** Fast parse with GuideME's own Markdown/MDX grammar before launching Minecraft. */
class CheckHandbookSyntax {
  public static void main(String[] args) throws Exception {
    int count = 0;
    try (var paths = Files.walk(Path.of(args[0]))) {
      for (var path : paths.filter(p -> p.toString().endsWith(".md")).toList()) {
        try {
          MdAst.fromMarkdown(Files.readString(path), new MdastOptions()
              .withSyntaxExtension(MdxSyntax.INSTANCE)
              .withSyntaxExtension(YamlFrontmatterSyntax.INSTANCE)
              .withSyntaxExtension(GfmTableSyntax.INSTANCE)
              .withSyntaxExtension(GfmStrikethroughSyntax.INSTANCE)
              .withMdastExtension(MdxMdastExtension.INSTANCE)
              .withMdastExtension(YamlFrontmatterExtension.INSTANCE)
              .withMdastExtension(GfmTableMdastExtension.INSTANCE)
              .withMdastExtension(GfmStrikethroughMdastExtension.INSTANCE));
          count++;
        } catch (Throwable error) { throw new RuntimeException(path.toString(), error); }
      }
    }
    System.out.println("PASS: GuideME parsed " + count + " handbook pages");
  }
}
