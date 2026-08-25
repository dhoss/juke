package in.stonecolddev.juke.page;

import in.stonecolddev.juke.user.JukeUser;
import io.soabase.recordbuilder.core.RecordBuilder;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;

@RecordBuilder
public record PageDTO(
    JukeUser author,
    String title,
    String slug,
    String body,
    Optional<PageDTO> parent,
    Set<PageDTO> children,
    Boolean approved,
    OffsetDateTime createdOn,
    OffsetDateTime publishedOn,
    Boolean isFrontPage
) implements PageDTOBuilder.With {
}