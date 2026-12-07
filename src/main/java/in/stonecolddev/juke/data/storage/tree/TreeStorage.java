package in.stonecolddev.juke.data.storage.tree;

import com.github.benmanes.caffeine.cache.CacheLoader;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.google.common.collect.MapDifference;
import com.google.common.collect.Maps;
import in.stonecolddev.juke.page.Query;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.conf.ParamType;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

import static in.stonecolddev.juke.data.storage.tree.DatabaseTree.findRootId;
import static org.jooq.impl.DSL.*;
import static org.jooq.impl.SQLDataType.*;

@Slf4j
public abstract class TreeStorage<T extends TreeRecord> {

  // TODO: CLEANUP

  private final DSLContext jooq;

  private final NamedParameterJdbcTemplate jdbcTemplate;

  private final TreeResultSet<T> treeResultSet;

  private final Map<String, TreeRecord> treeCache = new HashMap<>();

  // TODO: replace with cache wrapper
  private final LoadingCache<String, TreeRecord> treeCacheCaffeine;

  private final LoadingCache<Integer, NodeInfo> nodeInfoCacheCaffeine;

  private final LoadingCache<String, NodeInfo> nodeInfoCacheSlugIndexCaffeine;

  private final LoadingCache<Integer, Optional<Integer>> nodeToParentMappingCaffeine;

  private final LoadingCache<String, Boolean> rootNodeCache;

  private final TransactionTemplate transactionTemplate;

  public TreeStorage(
      DSLContext jooq,
      NamedParameterJdbcTemplate jdbcTemplate,
      TreeResultSet<T> treeResultSet,
      TransactionTemplate transactionTemplate
  ) {
    this.jooq = jooq;
    this.jdbcTemplate = jdbcTemplate;
    this.transactionTemplate = transactionTemplate;
    this.treeResultSet = treeResultSet;

    // TODO: we need a cache wrapper

    // TODO: move common code to method
    this.nodeInfoCacheCaffeine =
        Caffeine.newBuilder().build(
            CacheLoader.bulk(
                keys -> {
                  Map<Integer, NodeInfo> nodes = new HashMap<>();
                  for (Integer id : keys) {
                    nodes.put(id, findNodeInfoById(id));
                  }
                  return nodes;
                }
            )
        );

    this.nodeInfoCacheSlugIndexCaffeine =
        Caffeine.newBuilder().build(
            CacheLoader.bulk(
                keys -> {
                  Map<String, NodeInfo> nodes = new HashMap<>();
                  for (String slug : keys) {
                    nodes.put(slug, findNodeInfoBySlug(slug));
                  }
                  return nodes;
                }
            )
        );

    this.nodeToParentMappingCaffeine =
        Caffeine.newBuilder()
            .build(
                CacheLoader.bulk(
                    keys -> {
                      Map<Integer, Optional<Integer>> parentMapping = new HashMap<>();

                      for (Integer id : keys) {
                        parentMapping.put(id, findNodeInfoById(id).parentId());
                      }

                      return parentMapping;
                    }));

    // TODO: move common code to method
    this.rootNodeCache =
        Caffeine.newBuilder()
            .build(key -> findNodeInfoBySlug(key).parentId().isEmpty());

    this.treeCacheCaffeine =
        Caffeine.newBuilder()
            .build(
                CacheLoader.bulk(
                    keys -> {
                      Map<String, TreeRecord> trees = new HashMap<>();
                      for (String key : keys) {
                        TreeRecord treeRecord = findInDbBySlug(key)
                            .orElseThrow(
                                () -> new RuntimeException(
                                    "No such tree with slug " + key));
                        if (treeRecord.parentId().isEmpty()) {
                          trees.put(key, treeRecord);
                        }
                      }
                      return trees;

                    }));

  }

  // we want to track a few things about our node relationships
  // for certain cases that don't warrant building out or retrieving full TreeRecords
  record NodeInfo(Integer id, Optional<Integer> parentId, String slug) {
  }

  private NodeInfo findNodeInfoById(Integer id) {
    log.info("Loading node info for id {}", id);
    return findNodeInfoByColumn("id", id);
  }

  private NodeInfo findNodeInfoBySlug(String slug) {
    log.info("Loading node info for slug {}", slug);
    return findNodeInfoByColumn("slug", slug);
  }

  private NodeInfo findNodeInfoByColumn(String lookUpKey, Object lookUpValue) {
    // load a simple mapping of a node's id to its parent's id and its slug
    // this allows for a simple cache look up for child nodes instead of the rigamarole of db calls every time
    log.info("Loading node info for key {} value {}", lookUpKey, lookUpValue);

    return jdbcTemplate.queryForObject(
        Query.builder()
            .select("id", "parent_id", "slug")
            .from("page_trees")
            .where(lookUpKey + " = :" + lookUpKey)
            .compile()
            .compiled(),
        new MapSqlParameterSource().addValue(lookUpKey, lookUpValue),
        (rs, _) ->
            new NodeInfo(
                rs.getInt("id"),
                // TODO: move this to common method
                Optional.of(rs.getInt("parent_id"))
                    .filter(i -> !i.equals(0)),
                rs.getString("slug")));
  }

  public Optional<TreeRecord> find(TreeRecord tree) {
    return find(tree.slug());
  }

  // TODO: implement this: https://github.com/ben-manes/caffeine/tree/master/examples/indexable
  public Optional<TreeRecord> find(String slug) {

    // if the node we're looking for is a root node, carry on as usual
    if (isRootNode(slug)) {
      return Optional.of(
          treeCache.computeIfAbsent(
              slug,
              (k) ->
                  findInDbBySlug(k).orElseThrow(
                      // TODO: custom exceptions
                      () -> new RuntimeException(
                          "Can't find node by slug " + slug + " to populate in tree cache"))));
    } else {
      // otherwise, find the root node, retrieve its tree, pick out the node and return it
      return findChildBySlug(
          slug,
          findRootBySlug(slug).orElseThrow(
              // TODO: custom exceptions
              () -> new RuntimeException("Can't find root for slug " + slug)));
    }
  }

  private boolean isRootNode(String slug) {
    return rootNodeCache.get(
        slug, key -> findNodeInfoBySlug(key).parentId().isEmpty());
  }

  // TODO: this sucks rewrite it
  private Optional<TreeRecord> findRootBySlug(String slug) {

    NodeInfo nodeInfo = nodeInfoCacheSlugIndexCaffeine.get(slug);

    // populate nodeToParentMapping cache for current tree if needed
    Optional<Integer> maybeParent = nodeToParentMappingCaffeine.get(nodeInfo.id());
    while (maybeParent.isPresent()) {
      maybeParent =
          Optional.ofNullable(nodeToParentMappingCaffeine.get(maybeParent.get()))
              .flatMap(p -> p);
    }

    return Optional.ofNullable(
        treeCacheCaffeine.get(
            nodeInfoCacheCaffeine.get(
                findRootId(
                    nodeInfo.id(), nodeToParentMappingCaffeine.asMap())).slug()));
  }

  // TODO: memoize this
  private Optional<TreeRecord> findChildBySlug(String slug, TreeRecord parent) {
    // TODO: move common code to a method
    for (TreeRecord child : parent.children()) {
      if (child.slug().equals(slug)) {
        return Optional.of(child);
      }

      Optional<TreeRecord> maybeFound = findChildBySlug(slug, child);
      if (maybeFound.isPresent()) {
        return maybeFound;
      }
    }

    return Optional.empty();
  }


  public Optional<TreeRecord> findInDbBySlug(String slug) {

    // TODO: pull out table name, non-generic columns into configuration/specific TreeStorage implementations
    //       e.g.: PageTreeStorageService
    return jdbcTemplate.query(
        // TODO: make this a general query that can be customized with additional fields and joins etc
        Query.builder()
            .withRecursive(
                "tree",
                Query.builder()
                    .select(
                        "t.id",
                        "t.parent_id",
                        "t.approved",
                        "t.created_on",
                        "t.author_id",
                        "t.published_on",
                        "t.title",
                        "t.body",
                        "t.slug",
                        "t.is_front_page",
                        "array[id] as path",
                        "1 as depth"
                    )
                    .from("page_trees t")
                    .where("t.slug = :slug"),
                Query.builder()
                    .select(
                        "t.id",
                        "t.parent_id",
                        "t.approved",
                        "t.created_on",
                        "t.author_id",
                        "t.published_on",
                        "t.title",
                        "t.body",
                        "t.slug",
                        "t.is_front_page",
                        "tree.path || t.id",
                        "tree.depth +1 as depth"
                    )
                    .from("page_trees t")
                    .join("tree on t.parent_id = tree.id"),
                Query.builder()
                    .select(
                        "id",
                        "parent_id",
                        "approved",
                        "created_on",
                        "author_id",
                        "published_on",
                        "title",
                        "body",
                        "slug",
                        "is_front_page",
                        "path",
                        "depth"
                    )
                    .from("tree")
                    .orderBy("path"))
            .compiled(),
        new MapSqlParameterSource().addValues(Map.of("slug", slug)),
        treeResultSet.resultSetExtractor()
    );
  }

  // TODO: pagination
  // TODO: grab whatever we can out of the cache
  protected List<TreeRecord> listTrees() {

    var cte = name("tree")
        .as(
            select(
                field(name("t", "id"), INTEGER),
                field(name("t", "parent_id"), INTEGER),
                field(name("t", "approved"), BOOLEAN),
                field(name("t", "is_front_page"), BOOLEAN),
                field(name("t", "created_on"), TIMESTAMP),
                field(name("t", "author_id"), INTEGER),
                field(name("t", "published_on"), TIMESTAMP),
                field(name("t", "title"), VARCHAR),
                field(name("t", "body"), VARCHAR),
                field(name("t", "slug"), VARCHAR),
                array(field(name("t", "id"), INTEGER)).as("path"),
                inline(1).as("depth")
            )
                .from(table("page_trees").as("t"))
                .where(field("parent_id").isNull())
                .unionAll(
                    select(
                        field(name("t", "id"), INTEGER),
                        field(name("t", "parent_id"), INTEGER),
                        field(name("t", "approved"), BOOLEAN),
                        field(name("t", "is_front_page"), BOOLEAN),
                        field(name("t", "created_on"), TIMESTAMP),
                        field(name("t", "author_id"), INTEGER),
                        field(name("t", "published_on"), TIMESTAMP),
                        field(name("t", "title"), VARCHAR),
                        field(name("t", "body"), VARCHAR),
                        field(name("t", "slug"), VARCHAR),
                        arrayAppend(field(name("tree", "path"), INTEGER.getArrayType()), field(name("t", "id"), INTEGER)),
                        field(name("tree", "depth"), INTEGER).add(1).as("depth")
                    )
                        .from(table("page_trees").as("t"))
                        .join(table(name("tree")))
                        .on(field(name("t", "parent_id"), INTEGER)
                            .eq(field(name("tree", "id"), INTEGER)))
                )
        );
    return jdbcTemplate.query(
        jooq.withRecursive(cte)
            .select(
                field("id"),
                field("parent_id"),
                field("approved"),
                field("is_front_page"),
                field("created_on"),
                field("author_id"),
                field("published_on"),
                field("title"),
                field("body"),
                field("slug"),
                field("path"),
                field("depth")
            )
            .from(cte)
            .orderBy(field(name("path")))
            .getSQL(ParamType.INLINED), // TODO: create small wrapper for calling getSQL(ParamType.INLINED) for every query generated
        // Query.builder()
        //     .withRecursive(
        //         "tree",
        //         Query.builder()
        //             .select(
        //                 "t.id",
        //                 "t.parent_id",
        //                 "t.approved",
        //                 "t.created_on",
        //                 "t.author_id",
        //                 "t.published_on",
        //                 "t.title",
        //                 "t.body",
        //                 "t.slug",
        //                 "array[id] as path",
        //                 "1 as depth"
        //             )
        //             .from("page_trees t")
        //             .where("t.parent_id is null"),
        //         Query.builder()
        //             .select(
        //                 "t.id",
        //                 "t.parent_id",
        //                 "t.approved",
        //                 "t.created_on",
        //                 "t.author_id",
        //                 "t.published_on",
        //                 "t.title",
        //                 "t.body",
        //                 "t.slug",
        //                 "tree.path || t.id",
        //                 "tree.depth +1 as depth"
        //             )
        //             .from("page_trees t")
        //             .join("tree on t.parent_id = tree.id"),
        //         Query.builder()
        //             .select(
        //                 "id",
        //                 "parent_id",
        //                 "approved",
        //                 "created_on",
        //                 "author_id",
        //                 "published_on",
        //                 "title",
        //                 "body",
        //                 "slug",
        //                 "path",
        //                 "depth"
        //             )
        //             .from("tree")
        //             .orderBy("path"))
        //     .compiled(),
        treeResultSet.resultSetExtractorList()
    );
  }

  public TreeRecord create(TreeRecord tree) {

    String slug = tree.slug();
    TreeRecord createdTree = transactionTemplate.execute(_ -> {

      log.info("(insert) child count for node {}: {}", slug, tree.children().size());
      log.info("inserting node {}", slug);
      // TODO: maybe make this a method itself
      return treeCacheCaffeine.asMap().compute(
          slug, (key, _) -> {

            // TODO: pull generic query stuff into config object
            log.info("Updating cache for key {}", slug);
            jdbcTemplate.update(
                Query.builder()
                    .insert("page_trees")
                    .values(tree.valueMap())
                    .compile()
                    .compiled(),
                new MapSqlParameterSource().addValues(tree.valueMap())
            );

            return findInDbBySlug(key).orElseThrow(
                // TODO: custom exceptions
                () -> new RuntimeException(
                    "Can't find tree inside cache write through with slug " + slug));
          });
    });

    log.info("refreshing caches after insert");
    refreshTreeCaches(createdTree);

    log.info("adding child nodes if they exist");
    for (TreeRecord child : tree.children()) {
      addChild(tree, child);
    }

    Optional<Integer> maybeParent = createdTree.parentId();
    if (maybeParent.isPresent())
      return findChildBySlug(
          createdTree.slug(),
          findInDbBySlug(findNodeInfoById(maybeParent.get()).slug())
              .orElseThrow(() -> new RuntimeException("Can't find tree in db for parent id " + maybeParent)))
          .orElseThrow(() -> new RuntimeException("Can't findChildBySlug for child " + createdTree.slug()));


    // TODO: add test for create, make sure find hits cache after creating
    return createdTree;
  }

  public TreeRecord update(TreeRecord tree) {

    String slug = tree.slug();

    return transactionTemplate.execute(_ -> {

      log.info("(update) child count for node {}: {}", slug, tree.children().size());
      log.info("updating node {}", slug);
      // TODO: maybe make this a method itself
      return treeCacheCaffeine.asMap().compute(
          slug, (key, _) -> {

            TreeRecord oldTree = findInDbBySlug(slug)
                .orElseThrow(
                    // TODO: custom exceptions
                    () -> new RuntimeException(
                        "Can't find tree for update with slug " + slug));

            MapDifference<String, Object> mapDiff =
                Maps.difference(oldTree.valueMap(), tree.valueMap());
            Map<String, Object> newChangedValues =
                mapDiff.entriesDiffering()
                    .entrySet()
                    .stream()
                    .collect(
                        Collectors.toMap(
                            Map.Entry::getKey,
                            v -> v.getValue().rightValue()));

            if (mapDiff.areEqual() || newChangedValues.isEmpty()) {
              log.info("Trees are the same, or there were no changes made, not running update query");
              return oldTree;
            }

            // TODO: pull generic query stuff into config object
            Query update =
                Query.builder()
                    .update("page_trees")
                    .set(newChangedValues)
                    .where("slug = :slug")
                    .compile();
            // TODO: this should be taken care of by Query somehow
            newChangedValues.put("slug", slug);
            log.info("Updating cache for key {}", slug);
            jdbcTemplate.update(
                update.compiled(),
                // TODO: these should come from Query
                new MapSqlParameterSource().addValues(newChangedValues)
            );

            return findInDbBySlug(slug).orElseThrow(
                // TODO: custom exceptions
                () -> new RuntimeException(
                    "Can't find tree inside cache write through with slug " + slug));
          });
    });
  }

  public TreeRecord addChild(TreeRecord parent, TreeRecord child) {
    log.info("adding child {} to parentId {}", child.slug(), parent.slug());
    return create(child.reparent(parent));
  }

  private void refreshTreeCaches(TreeRecord updatedTree) {

    log.info("refreshing caches after update");
    try {
      log.info("refreshing nodeInfo cache");
      nodeInfoCacheCaffeine.refresh(updatedTree.id()).get();

      log.info("refreshing nodeInfoCacheSlugIndex cache");
      nodeInfoCacheSlugIndexCaffeine.refresh(updatedTree.slug()).get();

      log.info("refreshing nodeToParentMapping cache");
      nodeToParentMappingCaffeine.refresh(updatedTree.id()).get();

      log.info("refreshing rootNode cache");
      rootNodeCache.refresh(updatedTree.slug()).get();
      log.info("refresh complete for {}", updatedTree.slug());
    } catch (InterruptedException | ExecutionException | NullPointerException e) {
      throw new RuntimeException("error refreshing cache in create(): " + e);
    }
  }
}