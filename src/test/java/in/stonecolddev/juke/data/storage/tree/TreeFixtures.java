package in.stonecolddev.juke.data.storage.tree;

import com.github.slugify.Slugify;
import in.stonecolddev.juke.page.PageRecord;
import in.stonecolddev.juke.page.PageRecordBuilder;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static org.apache.commons.codec.digest.MurmurHash3.hash32x86;

public class TreeFixtures {

  public static final OffsetDateTime now =
      OffsetDateTime.parse(
              "2026-09-06 16:14:20 -0600",
              DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z"))
          .atZoneSameInstant(ZoneId.of("UTC"))
          .toOffsetDateTime();

  public static final PageRecord root = PageRecordBuilder.builder()
      .id(1)
      .authorId(1)
      .title("test root page")
      .slug("test-root-page")
      .body("test root page body")
      .path(List.of(1))
      .depth(1)
      .approved(true)
      .createdOn(now)
      .publishedOn(now)
      .isFrontPage(true)
      .build();

  public static final PageRecord firstChild = PageRecordBuilder.builder()
      .id(2)
      .authorId(1)
      .title("test root page first child page")
      .slug("test-root-page-first-child-page")
      .body("test root page first child page body")
      .path(List.of(1, 2))
      .depth(2)
      .parentId(Optional.of(root.id()))
      .approved(true)
      .isFrontPage(false)
      .createdOn(now)
      .publishedOn(now)
      .build();

  public static final PageRecord firstChildFirstChild = PageRecordBuilder.builder()
      .id(3)
      .authorId(1)
      .title("test root page first child page first child")
      .slug("test-root-page-first-child-page-first-child")
      .body("test root page first child page body first child")
      .path(List.of(1, 2, 3))
      .depth(3)
      .parentId(Optional.of(firstChild.id()))
      .approved(true)
      .isFrontPage(false)
      .createdOn(now)
      .publishedOn(now)
      .build();

  public static final PageRecord firstChildSecondChild = PageRecordBuilder.builder()
      .id(4)
      .authorId(1)
      .title("test root page first child page second child")
      .slug("test-root-page-first-child-page-second-child")
      .body("test root page first child page body second child")
      .path(List.of(1, 2, 4))
      .depth(3)
      .parentId(Optional.of(firstChild.id()))
      .approved(true)
      .isFrontPage(false)
      .createdOn(now)
      .publishedOn(now)
      .build();

  public static final PageRecord fullTree =
      root.withChildren(
          Set.of(
              firstChild.withChildren(
                  // resultset is sorted by path asc so these need to reflect that
                  Set.of(
                      firstChildFirstChild,
                      firstChildSecondChild)))); //,
  // firstChildFirstChild))));

  public static PageRecord newTreeRoot() {
    OffsetDateTime localNow = OffsetDateTime.now();
    return root.withId(5)
        .withSlug(toSlug(root))
        .withPath(List.of(5))
        .withBody(root.body() + localNow)
        .withTitle(root.title() + localNow)
        .withChildren(new HashSet<>())
        .withBody(root.body() + localNow);
  }

  public static String toSlug(PageRecord tree) {
    String title = tree.title();
    byte[] bytes = (title + tree.createdOn()).getBytes(StandardCharsets.UTF_8);
    return Slugify.builder()
        .build()
        .slugify(title +
            Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                    ByteBuffer.allocate(4)
                        .putInt(hash32x86(bytes, 0, bytes.length, 0))
                        .array()));
  }

  public static PageRecord newChild(PageRecord root) {
    Integer parentId = root.id();
    // TODO: sort this by path since it should be more accurate/stable than id
    Integer id = root.children().stream()
        .max(Comparator.comparing(TreeRecord::id))
        .map(TreeRecord::id)
        .orElseGet(() -> parentId + 1);

    List<Integer> path = new ArrayList<>(root.path());
    path.add(id);

    int depth = root.depth() + 1;

    PageRecord child = root.withId(id)
        .withParentId(Optional.of(parentId))
        .withPath(path)
        .withDepth(depth)
        .withTitle(root.title() + " child " + depth)
        .withBody(root.body() + " child " + depth);
    return child.withSlug(toSlug(child));
  }

}
