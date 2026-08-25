package in.stonecolddev.juke.page;

import in.stonecolddev.juke.data.storage.tree.TreeResultSet;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Optional;

@Component
public record PageTreeResultSet() implements TreeResultSet<PageRecord> {

  public String primaryKeyColumn() {
    return "id";
  }

  public PageRecord fromResultSet(ResultSet rs) throws SQLException {
    PageRecordBuilder pageRecord = PageRecordBuilder.builder();
    pageRecord.id(rs.getInt(primaryKeyColumn()));
    pageRecord.slug(rs.getString("slug"));
    pageRecord.title(rs.getString("title"));
    pageRecord.body(rs.getString("body"));
    pageRecord.authorId(rs.getInt("author_id"));
    pageRecord.path(
        new ArrayList<>(
            Arrays.asList(
                (Integer[]) rs.getArray("path").getArray())));
    pageRecord.depth(rs.getInt("depth"));
    pageRecord.approved(rs.getBoolean("approved"));
    pageRecord.isFrontPage(rs.getBoolean("is_front_page"));
    pageRecord.createdOn(
        rs.getObject("created_on", OffsetDateTime.class)
            .truncatedTo(ChronoUnit.SECONDS));
    pageRecord.publishedOn(
        rs.getObject("published_on", OffsetDateTime.class)
            .truncatedTo(ChronoUnit.SECONDS));


    // rs.getInt(...) will return 0 if the column value is null so we have to do this
    int parentId = rs.getInt("parent_id");
    if (parentId != 0) {
      pageRecord.parentId(Optional.of(parentId));
    }

    return pageRecord.build();
  }

}