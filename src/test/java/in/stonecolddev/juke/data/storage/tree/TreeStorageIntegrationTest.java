package in.stonecolddev.juke.data.storage.tree;

import in.stonecolddev.juke.page.PageRecord;
import in.stonecolddev.juke.page.PageService;
import in.stonecolddev.juke.util.AbstractDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Comparator;
import java.util.Optional;
import java.util.Set;

import static in.stonecolddev.juke.data.storage.tree.TreeFixtures.*;
import static in.stonecolddev.juke.util.Fixtures.Database.startDatabase;
import static in.stonecolddev.juke.util.Fixtures.Database.truncateDatabase;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers
@SpringBootTest
@ActiveProfiles("it-test")
@Tag("it-test")
public class TreeStorageIntegrationTest extends AbstractDatabaseTest {

  @Autowired
  private PageService treeStorage;

  @BeforeAll
  public static void beforeAll() {
    startDatabase();
  }

  @AfterEach
  public void afterEach() {
    truncateDatabase();
  }

  @Test
  public void find() {

    assertEquals(
        Optional.of(fullTree), treeStorage.find(fullTree.slug()));

    PageRecord firstChild = findChild(fullTree.children());
    assertEquals(Optional.of(firstChild), treeStorage.find(firstChild.slug()));

    PageRecord subChild = findChild(firstChild.children());
    assertEquals(Optional.of(subChild), treeStorage.find(subChild.slug()));
  }

  private PageRecord findChild(Set<TreeRecord> children) {
    return children.stream()
        .map(t -> (PageRecord) t)
        .min(Comparator.comparing(PageRecord::id))
        .orElseThrow(() -> new RuntimeException("Can't find a child in PageRecord set"));
  }

  // TODO: implement test for listTrees
  @Test
  public void listTrees() {
  }

  @Test
  public void create() {
    // TODO: test creating a full tree with children, children-children
    PageRecord newTree = newTreeRoot();
    assertEquals(newTree, treeStorage.create(newTree));
  }

  @Test
  public void addChild() {
    PageRecord newTree = newTreeRoot();
    newTree = (PageRecord) treeStorage.create(newTree);

    PageRecord childNode = newChild(newTree);

    // TODO: add test in create() to create tree with children
    assertEquals(
        childNode,
        treeStorage.addChild(newTree, childNode));
  }
}