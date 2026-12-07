package in.stonecolddev.juke.page;


import in.stonecolddev.juke.data.storage.tree.TreeResultSet;
import in.stonecolddev.juke.data.storage.tree.TreeStorage;
import in.stonecolddev.juke.ui.exception.PageNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.conf.ParamType;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.jooq.impl.DSL.*;

@Slf4j
@Component
public class PageService extends TreeStorage<PageRecord> {

  private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

  private final DSLContext jooq;

  public PageService(
      DSLContext jooq,
      NamedParameterJdbcTemplate namedParameterJdbcTemplate,
      TreeResultSet<PageRecord> treeResultSet,
      TransactionTemplate transactionTemplate
  ) {
    super(jooq, namedParameterJdbcTemplate, treeResultSet, transactionTemplate);
    this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
    this.jooq = jooq;
  }

  public PageDTO frontPage() {
    return findBySlugAndMapToDto(
        namedParameterJdbcTemplate.queryForObject(
            jooq.select(field("slug"))
                .from(table("page_trees"))
                .where(field("approved").eq(true))
                .and(field("is_front_page").eq(true))
                .and(field("published_on").lessThan(currentTimestamp()))
                .orderBy(field("published_on").desc())
                .limit(1)
                .getSQL(ParamType.INLINED),
            Map.of(),
            (rs, _) -> rs.getString("slug")));
  }

  // TODO: pagination for listPages()
  public List<PageDTO> listPages() {
    return listTrees().stream()
        .map(pr -> pageRecordToDTO((PageRecord) pr))
        .toList();
  }

  private PageDTO findBySlugAndMapToDto(String slug) {

    return pageRecordToDTO(
        (PageRecord) find(slug)
            .orElseThrow(
                () -> new PageNotFoundException("Front page not found")));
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

}