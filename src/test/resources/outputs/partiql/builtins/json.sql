--#[json-00]
SELECT JSON("t"['col_string']) AS "j" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-01]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-02]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a.b[0]' RETURNING INT) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-03]
SELECT JSON_VALUE("t"['col_string'], 'lax $."a b"' RETURNING BOOL) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-04]
SELECT JSON_VALUE("t"['col_string'], 'lax $[1].a' RETURNING DECIMAL(10,2)) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-05]
SELECT JSON_VALUE(JSON("t"['col_string']), 'lax $.a' RETURNING DOUBLE PRECISION) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-06]
SELECT JSON_QUERY("t"['col_string'], 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-07]
SELECT JSON_QUERY(JSON("t"['col_string']), 'lax $.a' WITH UNCONDITIONAL ARRAY WRAPPER) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-08]
SELECT JSON_EXISTS("t"['col_string'], 'lax $.a[1]') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-09]
SELECT JSON_VALUE("i", 'lax $.sku') AS "sku" FROM "default"."T_ALL_TYPES" AS "o" INNER JOIN JSON_QUERY(JSON("o"['col_string']), 'lax $.items') AS "i" ON true;

--#[json-10]
SELECT "i" AS "v" FROM "default"."T_ALL_TYPES" AS "o" INNER JOIN JSON("o"['col_string']) AS "i" ON true;

--#[json-11]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE path 'strict $.a' is not supported yet; use a lax path with only member and [n] steps"}];

--#[json-12]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE path 'lax $.a[*]' is not supported yet; use a lax path with only member and [n] steps"}];

--#[json-13]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE PASSING is not supported yet"}];

--#[json-14]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE DEFAULT ON EMPTY is not supported yet"}];

--#[json-15]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY WITH CONDITIONAL ARRAY WRAPPER is not supported yet"}];

--#[json-16]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY OMIT QUOTES is not supported yet"}];

--#[json-17]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON(... WITH UNIQUE KEYS) is not supported yet"}];

--#[json-18]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE RETURNING DATE is not supported yet"}];

--#[json-19]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY RETURNING is not supported yet"}];

--#[json-20]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_EXISTS TRUE ON ERROR is not supported yet"}];

--#[json-21]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with an input that isn't a string or a value of type JSON when the query is compiled is not supported yet"}];

--#[json-22]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE JSON_EXISTS("t"['col_string'], 'lax $.b');

--#[json-23]
SELECT JSON_VALUE(CAST(NULL AS VARCHAR), 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-24]
SELECT JSON_VALUE("t"['col_char'], 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-25]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a' RETURNING SMALLINT) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-26]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a' RETURNING TINYINT) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-27]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a' RETURNING REAL) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-28]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a' RETURNING VARCHAR(10)) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-29]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a' RETURNING CHAR(5)) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-30]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a[0][1].b') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-31]
SELECT JSON_VALUE("t"['col_string'], 'lax $[0][1]') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-32]
SELECT JSON_VALUE("t"['col_string'], 'lax $."a\"b"') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-33]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a."0"') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-34]
SELECT JSON_VALUE("t"['col_string'], 'lax $.a.b.c.d.e.f') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-35]
SELECT JSON_VALUE("t"['col_string'], 'lax $') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-36]
SELECT JSON_QUERY("t"['col_string'], 'lax $.a' WITH UNCONDITIONAL ARRAY WRAPPER) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-37]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY EMPTY ARRAY ON EMPTY is not supported yet"}];

--#[json-38]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE DEFAULT ON ERROR is not supported yet"}];

--#[json-39]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_EXISTS UNKNOWN ON ERROR is not supported yet"}];

--#[json-40]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="ITERATE is not yet supported"}];

--#[json-41]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Comparing a value of type JSON is not supported"}];

--#[json-42]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Grouping by a value of type JSON is not supported"}];

--#[json-43]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Ordering by a value of type JSON is not supported"}];

--#[json-44]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="DISTINCT over a value of type JSON is not supported"}];

--#[json-45]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="UNION, INTERSECT or EXCEPT without ALL over a value of type JSON is not supported"}];

--#[json-46]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="More than 8 SQL/JSON operators nested in one another is not supported"}];

--#[json-47]
SELECT JSON_VALUE("t"['col_string'], 'lax $."a\\b"') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-48]
SELECT JSON_VALUE("t"['col_string'], 'lax $."a.b"') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-49]
SELECT JSON_VALUE("t"['col_struct_simple']['level1_col_string'], 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-50]
SELECT JSON_QUERY("t"['col_string'], 'lax $.a' WITH UNCONDITIONAL ARRAY WRAPPER) AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE JSON_EXISTS(JSON("t"['col_string']), 'lax $.b');

--#[json-51]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE path 'lax $[2147483648]' is not supported yet; use a lax path with only member and [n] steps"}];

--#[json-52]
(SELECT JSON("t"['col_string']) AS "j" FROM "default"."T_ALL_TYPES" AS "t") UNION ALL (SELECT JSON("t"['col_string']) AS "j" FROM "default"."T_ALL_TYPES" AS "t");

--#[json-53]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MAX of a value of type JSON is not supported"}];

--#[json-54]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="A DISTINCT aggregate over a value of type JSON is not supported"}];

--#[json-55]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Comparing a value of type JSON is not supported"}];

--#[json-56]
SELECT count(JSON("t"['col_string'])) AS "c" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-57]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MIN of a value of type JSON is not supported"}];

--#[json-58]
SELECT "x"['col_string'] AS "s" FROM "default"."T_ALL_TYPES" AS "o" INNER JOIN JSON("o"['col_string']) AS "i" ON true INNER JOIN "default"."T_ALL_TYPES" AS "x" ON true;
