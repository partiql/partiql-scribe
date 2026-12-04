-- SQL/JSON operators over JSON text in a STRING column, and FROM over an SQL/JSON array.
-- Each target translates lax-mode paths with .member and [index] steps; the rest is an error.

--#[json-00]
SELECT JSON(t.col_string) AS j FROM T_ALL_TYPES AS t;

--#[json-01]
SELECT JSON_VALUE(t.col_string, 'lax $.a') AS v FROM T_ALL_TYPES AS t;

--#[json-02]
SELECT JSON_VALUE(t.col_string, 'lax $.a.b[0]' RETURNING INT) AS v FROM T_ALL_TYPES AS t;

--#[json-03]
SELECT JSON_VALUE(t.col_string, 'lax $."a b"' RETURNING BOOLEAN) AS v FROM T_ALL_TYPES AS t;

--#[json-04]
SELECT JSON_VALUE(t.col_string, 'lax $[1].a' RETURNING DECIMAL(10, 2)) AS v FROM T_ALL_TYPES AS t;

--#[json-05]
SELECT JSON_VALUE(JSON(t.col_string), 'lax $.a' RETURNING DOUBLE PRECISION) AS v FROM T_ALL_TYPES AS t;

--#[json-06]
SELECT JSON_QUERY(t.col_string, 'lax $.a') AS v FROM T_ALL_TYPES AS t;

--#[json-07]
SELECT JSON_QUERY(JSON(t.col_string), 'lax $.a' WITH ARRAY WRAPPER) AS v FROM T_ALL_TYPES AS t;

--#[json-08]
SELECT JSON_EXISTS(t.col_string, 'lax $.a[1]') AS v FROM T_ALL_TYPES AS t;

--#[json-09]
SELECT JSON_VALUE(i, 'lax $.sku') AS sku FROM T_ALL_TYPES AS o, JSON_QUERY(JSON(o.col_string), 'lax $.items') AS i;

--#[json-10]
SELECT i AS v FROM T_ALL_TYPES AS o, JSON(o.col_string) AS i;

--#[json-11]
SELECT JSON_VALUE(t.col_string, 'strict $.a') AS v FROM T_ALL_TYPES AS t;

--#[json-12]
SELECT JSON_VALUE(t.col_string, 'lax $.a[*]') AS v FROM T_ALL_TYPES AS t;

--#[json-13]
SELECT JSON_VALUE(t.col_string, 'lax $.a' PASSING 1 AS x) AS v FROM T_ALL_TYPES AS t;

--#[json-14]
SELECT JSON_VALUE(t.col_string, 'lax $.a' DEFAULT 'none' ON EMPTY) AS v FROM T_ALL_TYPES AS t;

--#[json-15]
SELECT JSON_QUERY(t.col_string, 'lax $.a' WITH CONDITIONAL ARRAY WRAPPER) AS v FROM T_ALL_TYPES AS t;

--#[json-16]
SELECT JSON_QUERY(t.col_string, 'lax $.a' OMIT QUOTES) AS v FROM T_ALL_TYPES AS t;

--#[json-17]
SELECT JSON(t.col_string WITH UNIQUE KEYS) AS j FROM T_ALL_TYPES AS t;

--#[json-18]
SELECT JSON_VALUE(t.col_string, 'lax $.a' RETURNING DATE) AS v FROM T_ALL_TYPES AS t;

--#[json-19]
SELECT JSON_QUERY(t.col_string, 'lax $.a' RETURNING STRING) AS v FROM T_ALL_TYPES AS t;

--#[json-20]
SELECT JSON_EXISTS(t.col_string, 'lax $.a' TRUE ON ERROR) AS v FROM T_ALL_TYPES AS t;

--#[json-21]
SELECT JSON_VALUE(t.col_any, 'lax $.a') AS v FROM T_ALL_TYPES AS t;

--#[json-22]
SELECT JSON_VALUE(t.col_string, 'lax $.a') AS v FROM T_ALL_TYPES AS t WHERE JSON_EXISTS(t.col_string, 'lax $.b');

--#[json-23]
SELECT JSON_VALUE(NULL, 'lax $.a') AS v FROM T_ALL_TYPES AS t;

--#[json-24]
SELECT JSON_VALUE(t.col_char, 'lax $.a') AS v FROM T_ALL_TYPES AS t;

--#[json-25]
SELECT JSON_VALUE(t.col_string, 'lax $.a' RETURNING SMALLINT) AS v FROM T_ALL_TYPES AS t;

--#[json-26]
SELECT JSON_VALUE(t.col_string, 'lax $.a' RETURNING TINYINT) AS v FROM T_ALL_TYPES AS t;

--#[json-27]
SELECT JSON_VALUE(t.col_string, 'lax $.a' RETURNING REAL) AS v FROM T_ALL_TYPES AS t;

--#[json-28]
SELECT JSON_VALUE(t.col_string, 'lax $.a' RETURNING VARCHAR(10)) AS v FROM T_ALL_TYPES AS t;

--#[json-29]
SELECT JSON_VALUE(t.col_string, 'lax $.a' RETURNING CHAR(5)) AS v FROM T_ALL_TYPES AS t;

--#[json-30]
SELECT JSON_VALUE(t.col_string, 'lax $.a[0][1].b') AS v FROM T_ALL_TYPES AS t;

--#[json-31]
SELECT JSON_VALUE(t.col_string, 'lax $[0][1]') AS v FROM T_ALL_TYPES AS t;

--#[json-32]
SELECT JSON_VALUE(t.col_string, 'lax $."a\"b"') AS v FROM T_ALL_TYPES AS t;

--#[json-33]
SELECT JSON_VALUE(t.col_string, 'lax $.a."0"') AS v FROM T_ALL_TYPES AS t;

--#[json-34]
SELECT JSON_VALUE(t.col_string, 'lax $.a.b.c.d.e.f') AS v FROM T_ALL_TYPES AS t;

--#[json-35]
SELECT JSON_VALUE(t.col_string, 'lax $') AS v FROM T_ALL_TYPES AS t;

--#[json-36]
SELECT JSON_QUERY(t.col_string, 'lax $.a' WITH ARRAY WRAPPER) AS v FROM T_ALL_TYPES AS t;

--#[json-37]
SELECT JSON_QUERY(t.col_string, 'lax $.a' EMPTY ARRAY ON EMPTY) AS v FROM T_ALL_TYPES AS t;

--#[json-38]
SELECT JSON_VALUE(t.col_string, 'lax $.a' DEFAULT 'none' ON ERROR) AS v FROM T_ALL_TYPES AS t;

--#[json-39]
SELECT JSON_EXISTS(t.col_string, 'lax $.a' UNKNOWN ON ERROR) AS v FROM T_ALL_TYPES AS t;

--#[json-40]
SELECT n AS n FROM T_ALL_TYPES AS o, JSON(o.col_string) AS i AT n;

--#[json-41]
SELECT t.col_int32 AS v FROM T_ALL_TYPES AS t WHERE JSON(t.col_string) = JSON(t.col_string);

--#[json-42]
SELECT COUNT(*) AS c FROM T_ALL_TYPES AS t GROUP BY JSON(t.col_string);

--#[json-43]
SELECT t.col_int32 AS v FROM T_ALL_TYPES AS t ORDER BY JSON(t.col_string);

--#[json-44]
SELECT DISTINCT JSON(t.col_string) AS j FROM T_ALL_TYPES AS t;

--#[json-45]
SELECT JSON(t.col_string) AS j FROM T_ALL_TYPES AS t UNION SELECT JSON(t.col_string) AS j FROM T_ALL_TYPES AS t;

--#[json-46]
SELECT JSON_QUERY(JSON_QUERY(JSON_QUERY(JSON_QUERY(JSON_QUERY(JSON_QUERY(JSON_QUERY(JSON_QUERY(JSON_QUERY(t.col_string, 'lax $.a'), 'lax $.a'), 'lax $.a'), 'lax $.a'), 'lax $.a'), 'lax $.a'), 'lax $.a'), 'lax $.a'), 'lax $.a') AS v FROM T_ALL_TYPES AS t;

--#[json-47]
SELECT JSON_VALUE(t.col_string, 'lax $."a\\b"') AS v FROM T_ALL_TYPES AS t;

--#[json-48]
SELECT JSON_VALUE(t.col_string, 'lax $."a.b"') AS v FROM T_ALL_TYPES AS t;

--#[json-49]
SELECT JSON_VALUE(t.col_struct_simple.level1_col_string, 'lax $.a') AS v FROM T_ALL_TYPES AS t;

--#[json-50]
SELECT JSON_QUERY(t.col_string, 'lax $.a' WITH ARRAY WRAPPER) AS v FROM T_ALL_TYPES AS t WHERE JSON_EXISTS(JSON(t.col_string), 'lax $.b');

--#[json-51]
SELECT JSON_VALUE(t.col_string, 'lax $[2147483648]') AS v FROM T_ALL_TYPES AS t;

--#[json-52]
SELECT JSON(t.col_string) AS j FROM T_ALL_TYPES AS t UNION ALL SELECT JSON(t.col_string) AS j FROM T_ALL_TYPES AS t;

--#[json-53]
-- MAX orders its argument, which compares values of type JSON
SELECT MAX(JSON(t.col_string)) AS m FROM T_ALL_TYPES AS t;

--#[json-54]
-- A DISTINCT aggregate deduplicates its argument
SELECT COUNT(DISTINCT JSON(t.col_string)) AS c FROM T_ALL_TYPES AS t;

--#[json-55]
-- NULLIF compares its operands
SELECT NULLIF(JSON(t.col_string), JSON(t.col_string)) AS n FROM T_ALL_TYPES AS t;

--#[json-56]
-- COUNT doesn't compare, so it is translated
SELECT COUNT(JSON(t.col_string)) AS c FROM T_ALL_TYPES AS t;

--#[json-57]
-- MIN as a window function
SELECT MIN(JSON(t.col_string)) OVER () AS m FROM T_ALL_TYPES AS t;

--#[json-58]
-- A FROM item after FROM over a value of type JSON
SELECT x.col_string AS s FROM T_ALL_TYPES AS o, JSON(o.col_string) AS i, T_ALL_TYPES AS x;
