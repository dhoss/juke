package in.stonecolddev.juke.data.storage.tree;

import in.stonecolddev.juke.page.PageDTO;
import in.stonecolddev.juke.page.PageDTOBuilder;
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
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static in.stonecolddev.juke.data.storage.tree.TreeFixtures.*;
import static in.stonecolddev.juke.util.Fixtures.Database.startDatabase;
import static in.stonecolddev.juke.util.Fixtures.Database.truncateDatabase;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers
@SpringBootTest
@ActiveProfiles("it-test")
@Tag("it-test")
public class PageServiceIntegrationTest extends AbstractDatabaseTest {

  @Autowired
  private PageService pageService;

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
        Optional.of(fullTree), pageService.find(fullTree.slug()));

    PageRecord firstChild = findChild(fullTree.children());
    assertEquals(Optional.of(firstChild), pageService.find(firstChild.slug()));

    PageRecord subChild = findChild(firstChild.children());
    assertEquals(Optional.of(subChild), pageService.find(subChild.slug()));
  }

  private PageRecord findChild(Set<TreeRecord> children) {
    return children.stream()
        .map(t -> (PageRecord) t)
        .min(Comparator.comparing(PageRecord::id))
        .orElseThrow(() -> new RuntimeException("Can't find a child in PageRecord set"));
  }

  @Test
  public void listTrees() {
    assertEquals(
        Stream.of(fullTree)
            .map(this::pageRecordToDTO)
            .toList(),
        pageService.listPages());
  }

  private PageDTO pageRecordToDTO(PageRecord pr) {

    return PageDTOBuilder.builder()
        .approved(pr.approved())
        .author(pr.author())
        .body(pr.body())
        .children(
            pr.children()
                .stream()
                .map(c -> pageRecordToDTO((PageRecord) c))
                .collect(Collectors.toSet()))
        .createdOn(pr.createdOn())
        .publishedOn(pr.publishedOn())
        .title(pr.title())
        .slug(pr.slug())
        .build();
  }

  @Test
  public void create() {
    // TODO: test creating a full tree with children, children-children
    PageRecord newTree = newTreeRoot();
    assertEquals(newTree, pageService.create(newTree));
  }

  @Test
  public void addChild() {
    PageRecord newTree = newTreeRoot();
    newTree = (PageRecord) pageService.create(newTree);

    PageRecord childNode = newChild(newTree);

    // TODO: add test in create() to create tree with children
    assertEquals(
        childNode,
        pageService.addChild(newTree, childNode));
  }
}