create table page_trees
(
    id            integer      not null generated always as identity primary key,
    author_id     integer      not null references authors (id),
    title         varchar(200) not null unique,
    slug          varchar(100) not null unique,
    body          varchar      not null,
    parent_id     integer references page_trees (id),
    approved      boolean default false,
    is_front_page boolean default false,
    created_on    timestamptz  not null,
    published_on  timestamptz,
    updated_on    timestamptz
);

insert into page_trees( id
                      , author_id
                      , title
                      , slug
                      , body
                      , parent_id
                      , approved
                      , is_front_page
                      , created_on
                      , published_on)
    overriding system value
values (1, (select id from users limit 1), 'test root page', 'test-root-page', 'test root page body', null, true, true,
        '2026-09-06 16:14:20.231 -0600',
        '2026-09-06 16:14:20.231 -0600'),
       (2, (select id from users limit 1), 'test root page first child page', 'test-root-page-first-child-page',
        'test root page first child page body', 1, true, false,
        '2026-09-06 16:14:20.231 -0600',
        '2026-09-06 16:14:20.231 -0600'),
       (3, (select id from users limit 1), 'test root page first child page first child',
        'test-root-page-first-child-page-first-child',
        'test root page first child page body first child', 2, true, false,
        '2026-09-06 16:14:20.231 -0600',
        '2026-09-06 16:14:20.231 -0600'),
       (4, (select id from users limit 1), 'test root page first child page second child',
        'test-root-page-first-child-page-second-child',
        'test root page first child page body second child', 2, true, false,
        '2026-09-06 16:14:20.231 -0600',
        '2026-09-06 16:14:20.231 -0600')
;


-- reset the id sequence after inserting using 'overriding system value'
select setval(
               pg_get_serial_sequence('page_trees', 'id'),
               coalesce((select max(id) from page_trees), 1),
               (select max(id) is not null from page_trees)
       );
