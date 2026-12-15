-- Redshift returns 2017-01-03 03:04:05.006
--#[date-add]
DATEADD(DAY, 1, TIMESTAMP '2017-01-02 03:04:05.006');

-- Current timestamp converted to UTC (not run: time-dependent)
--#[utcnow]
sysdate;

-- True when the collection holds the value (not run: needs a table)
--#[contains]
SELECT 1 <= (SELECT COUNT(___partiql_scribe_contains_element___) FROM "p"."items" AS ___partiql_scribe_contains_element___ WHERE ___partiql_scribe_contains_element___ IN ('x')) AS "c" FROM (SELECT "p"."items", "p"."e""),f", "p"."e`),f", "p"."dyn" FROM "test"."payload" AS "p") AS "p";

-- A double quote in the field name is doubled in the delimited identifier (not run: needs a table)
--#[contains-embedded-quote]
SELECT 1 <= (SELECT COUNT(___partiql_scribe_contains_element___) FROM "p"."e""),f" AS ___partiql_scribe_contains_element___ WHERE ___partiql_scribe_contains_element___ IN ('x')) AS "c" FROM (SELECT "p"."items", "p"."e""),f", "p"."e`),f", "p"."dyn" FROM "test"."payload" AS "p") AS "p";

-- A backtick in the field name needs no escape in a double-quoted identifier (not run: needs a table)
--#[contains-embedded-backtick]
SELECT 1 <= (SELECT COUNT(___partiql_scribe_contains_element___) FROM "p"."e`),f" AS ___partiql_scribe_contains_element___ WHERE ___partiql_scribe_contains_element___ IN ('x')) AS "c" FROM (SELECT "p"."items", "p"."e""),f", "p"."e`),f", "p"."dyn" FROM "test"."payload" AS "p") AS "p";

-- Rejected: SELECT VALUE of a non-struct
--#[contains-embedded-quote-select-value]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="SELECT VALUE is not supported by SQL targets unless it is a struct with string-literal keys (e.g. SELECT VALUE {'a': a}); use a SELECT list instead"}];

-- Redshift returns 12649216
--#[hex-to-bigint]
STRTOL('00C10300', 16);

-- Redshift returns -255
--#[hex-to-bigint-negative]
STRTOL('-FF', 16);

-- Redshift returns -9223372036854775808
--#[hex-to-bigint-min]
STRTOL('-8000000000000000', 16);

-- Redshift returns 1483326245
--#[to-unixtime]
CAST(DATE_PART(EPOCH, date_trunc('second', TIMESTAMP '2017-01-02 03:04:05.006')) AS BIGINT);

-- Redshift returns 1483326245
--#[to-unixtime-fraction]
CAST(DATE_PART(EPOCH, date_trunc('second', TIMESTAMP '2017-01-02 03:04:05.6')) AS BIGINT);

-- Redshift returns -1
--#[to-unixtime-pre-epoch]
CAST(DATE_PART(EPOCH, date_trunc('second', TIMESTAMP '1969-12-31 23:59:59.6')) AS BIGINT);

-- Redshift returns 253402300799
--#[to-unixtime-max]
CAST(DATE_PART(EPOCH, date_trunc('second', TIMESTAMP '9999-12-31 23:59:59.999999')) AS BIGINT);

-- Redshift returns 8
--#[pow]
"pow"(2, 3);

-- Redshift returns 2020-08-13 23:20:30.123000
--#[date-trunc-millisecond]
date_trunc('millisecond', TIMESTAMP '2020-08-13 23:20:30.123456');

-- Redshift returns 2020-08-13 23:20:30.000000
--#[date-trunc-second]
date_trunc('second', TIMESTAMP '2020-08-13 23:20:30.123456');

-- Redshift returns 2020-08-13 23:20:00.000000
--#[date-trunc-minute]
date_trunc('minute', TIMESTAMP '2020-08-13 23:20:30.123456');

-- Redshift returns 2020-08-13 23:00:00.000000
--#[date-trunc-hour]
date_trunc('hour', TIMESTAMP '2020-08-13 23:20:30.123456');

-- Redshift returns 2020-08-13 00:00:00.000000
--#[date-trunc-day]
date_trunc('day', TIMESTAMP '2020-08-13 23:20:30.123456');

-- Redshift returns 2020-12-28 00:00:00.000000
--#[date-trunc-week]
date_trunc('week', TIMESTAMP '2021-01-03 23:59:00');

-- Redshift returns 2020-08-01 00:00:00.000000
--#[date-trunc-month]
date_trunc('month', TIMESTAMP '2020-08-13 23:20:30.123456');

-- Redshift returns 2020-07-01 00:00:00.000000
--#[date-trunc-quarter]
date_trunc('quarter', TIMESTAMP '2020-08-13 23:20:30.123456');

-- Redshift returns 2020-01-01 00:00:00.000000
--#[date-trunc-year]
date_trunc('year', TIMESTAMP '2020-08-13 23:20:30.123456');

-- Redshift returns 2020-01-01 00:00:00.000000
--#[date-trunc-upper-case-part]
date_trunc('year', TIMESTAMP '2020-08-13 23:20:30.123456');

-- Redshift returns 2020-02-01 00:00:00.000000
--#[date-trunc-leap-day]
date_trunc('month', TIMESTAMP '2020-02-29 12:00:00');

-- Redshift returns 2020-07-01 00:00:00.000000
--#[date-trunc-date]
date_trunc('quarter', CAST(DATE '2020-08-13' AS TIMESTAMP));

-- Redshift returns 2019-12-30 00:00:00.000000
--#[date-trunc-date-week]
date_trunc('week', CAST(DATE '2020-01-01' AS TIMESTAMP));

-- Rejected: the target uses the session time zone instead of the value's own offset
--#[date-trunc-zoned]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: Trino has no microsecond
--#[date-trunc-microsecond]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: Spark and Trino have no decade
--#[date-trunc-decade]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: plural spellings such as days are not accepted
--#[date-trunc-plural-part]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Redshift returns 2020-12-31 23:59:59.999
--#[to-char]
TO_CHAR(TIMESTAMP '2020-12-31 23:59:59.999999', 'YYYY-MM-DD HH24:MI:SS.MS');

-- Redshift returns 2020-08-13 23:20:30.123
--#[to-char-lower-case]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'yyyy-mm-dd hh24:mi:ss.ms');

-- Redshift returns 2020/08/13
--#[to-char-slash]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'YYYY/MM/DD');

-- Redshift returns 13.08.2020
--#[to-char-dot]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'DD.MM.YYYY');

-- Redshift returns 2020_08_13
--#[to-char-underscore]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'YYYY_MM_DD');

-- Redshift returns 23;20;30
--#[to-char-semicolon]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'HH24;MI;SS');

-- Redshift returns 08, 13 2020
--#[to-char-comma-space]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'MM, DD YYYY');

-- Redshift returns 2020 01 08 2
--#[to-char-digits]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'YYYY 01 MM 2');

-- Redshift returns 20200813232030123
--#[to-char-no-separators]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'YYYYMMDDHH24MISSMS');

-- Redshift returns 12:00 PM
--#[to-char-noon]
TO_CHAR(TIMESTAMP '2020-08-13 12:00:00', 'HH12:MI AM');

-- Redshift returns 12:30 AM
--#[to-char-midnight]
TO_CHAR(TIMESTAMP '2020-08-13 00:30:00', 'HH12:MI AM');

-- Redshift returns 2020-366
--#[to-char-day-of-year]
TO_CHAR(TIMESTAMP '2020-12-31 08:00:00', 'YYYY-DDD');

-- Redshift returns 05/03/04
--#[to-char-two-digit-year]
TO_CHAR(TIMESTAMP '2005-03-04 05:06:07', 'YY/MM/DD');

-- Redshift returns 30.045 30.045
--#[to-char-ff3]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.045678', 'SS.MS SS.MS');

-- Redshift returns 2020/08/13 12:00:00 AM
--#[to-char-date]
TO_CHAR(CAST(DATE '2020-08-13' AS TIMESTAMP), 'yyyy/mm/dd hh12:mi:ss AM');

-- Rejected: the target uses the session time zone instead of the value's own offset
--#[to-char-zoned]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: double-quoted text is quoted differently in each target
--#[to-char-double-quote]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: a backtick
--#[to-char-backtick]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: a single quote is a quote character in Spark and Trino patterns
--#[to-char-single-quote]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: a backslash
--#[to-char-backslash]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: % starts a DuckDB strftime specifier
--#[to-char-percent]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: # is reserved in Java patterns
--#[to-char-hash]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: [ and ] mark optional sections in Java patterns
--#[to-char-brackets]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: a pipe
--#[to-char-pipe]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: a plus sign
--#[to-char-plus]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: a letter that is not a pattern
--#[to-char-letter]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: names are padded and localized differently
--#[to-char-month-name]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: day names
--#[to-char-day-name]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: fill mode
--#[to-char-fill-mode]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: ordinal suffixes
--#[to-char-ordinal]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: patterns outside the supported subset
--#[to-char-quarter]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: microseconds
--#[to-char-microseconds]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: mixed case is text, not a pattern
--#[to-char-mixed-case]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: AM and PM only in upper case
--#[to-char-lower-case-meridiem]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: an empty template
--#[to-char-empty]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Redshift returns 0808
--#[to-char-merged-month]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'MMMM');

-- Redshift returns 202020
--#[to-char-merged-year]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'YYYYYY');

-- Redshift returns 123123
--#[to-char-merged-milliseconds]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'MSMS');

-- Redshift returns 2323
--#[to-char-merged-hour]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'HH24HH24');

-- Redshift returns 1111
--#[to-char-merged-hour-12]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'HH12HH12');

-- Redshift returns 2020
--#[to-char-merged-minute]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'MIMI');

-- Redshift returns PMPM
--#[to-char-merged-meridiem]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'AMAM');

-- Redshift returns 30123 22613
--#[to-char-adjacent-different-letters]
TO_CHAR(TIMESTAMP '2020-08-13 23:20:30.123456', 'SSMS DDDDD');

-- Rejected: a dynamic argument's run-time type is unknown
--#[date-trunc-dynamic]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Rejected: a dynamic argument's run-time type is unknown
--#[to-char-dynamic]
[ScribeException{code=UNSUPPORTED_OPERATION}];

-- Redshift returns 13226
--#[to-char-mixed-case-day]
TO_CHAR(TIMESTAMP '2024-08-13 23:20:30.123456', 'ddDDD');

-- Redshift returns 242024
--#[to-char-mixed-case-year]
TO_CHAR(TIMESTAMP '2024-08-13 23:20:30.123456', 'yyYYYY');

-- Redshift returns 3030
--#[to-char-mixed-case-seconds]
TO_CHAR(TIMESTAMP '2024-08-13 23:20:30.123456', 'ssSS');

-- Redshift returns NULL
--#[date-trunc-null]
date_trunc('day', CAST(NULL AS TIMESTAMP));

-- Redshift returns NULL
--#[to-char-null]
TO_CHAR(CAST(NULL AS TIMESTAMP), 'YYYY');
