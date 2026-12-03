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
