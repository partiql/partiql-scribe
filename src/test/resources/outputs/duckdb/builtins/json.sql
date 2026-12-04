--#[json-00]
SELECT "json"("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-01]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-02]
SELECT CASE json_type(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a.b[0]')) WHEN 'BOOLEAN' THEN TRY_CAST(CAST(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a.b[0]') AS BOOLEAN) AS INT) ELSE TRY_CAST(round_even(TRY_CAST(json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a.b[0]'), '$') AS DECIMAL(38,18)), 0) AS INT) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-03]
SELECT CASE json_type(json_value(TRY_CAST("t"."col_string" AS JSON), '$."a b"')) WHEN 'BOOLEAN' THEN CAST(json_value(TRY_CAST("t"."col_string" AS JSON), '$."a b"') AS BOOLEAN) WHEN 'VARCHAR' THEN CASE regexp_extract(lower(json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$."a b"'), '$')), '^[\t-\r\x{1C}-\x{1F}\p{Z}]*(true|false)[\t-\r\x{1C}-\x{1F}\p{Z}]*$', 1) WHEN 'true' THEN true WHEN 'false' THEN false END ELSE TRY_CAST(json_value(TRY_CAST("t"."col_string" AS JSON), '$."a b"') AS DOUBLE) <> 0 END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-04]
SELECT CASE json_type(json_value(TRY_CAST("t"."col_string" AS JSON), '$[1].a')) WHEN 'BOOLEAN' THEN TRY_CAST(CAST(json_value(TRY_CAST("t"."col_string" AS JSON), '$[1].a') AS BOOLEAN) AS DECIMAL(10,2)) ELSE TRY_CAST(json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$[1].a'), '$') AS DECIMAL(10,2)) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-05]
SELECT CASE json_type(json_value("json"("t"."col_string"), '$.a')) WHEN 'BOOLEAN' THEN TRY_CAST(CAST(json_value("json"("t"."col_string"), '$.a') AS BOOLEAN) AS DOUBLE) ELSE TRY_CAST(json_extract_string(json_value("json"("t"."col_string"), '$.a'), '$') AS DOUBLE) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-06]
SELECT CAST(json_extract(TRY_CAST("t"."col_string" AS JSON), '$.a') AS VARCHAR) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-07]
SELECT "json"(('[' || json_extract("json"("t"."col_string"), '$.a')) || ']') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-08]
SELECT json_valid("t"."col_string") AND json_exists(TRY_CAST("t"."col_string" AS JSON), '$.a[1]') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-09]
SELECT json_extract_string(json_value("i", '$.sku'), '$') AS "sku" FROM "default"."T_ALL_TYPES" AS "o" CROSS JOIN UNNEST(CAST(json_extract("json"("o"."col_string"), '$.items') AS JSON[])) AS "_i"("i");

--#[json-10]
SELECT "i" AS "v" FROM "default"."T_ALL_TYPES" AS "o" CROSS JOIN UNNEST(CAST("json"("o"."col_string") AS JSON[])) AS "_i"("i");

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
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE json_valid("t"."col_string") AND json_exists(TRY_CAST("t"."col_string" AS JSON), '$.b');

--#[json-23]
SELECT json_extract_string(json_value(TRY_CAST(CAST(NULL AS VARCHAR) AS JSON), '$.a'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-24]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_char" AS JSON), '$.a'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-25]
SELECT CASE json_type(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a')) WHEN 'BOOLEAN' THEN TRY_CAST(CAST(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a') AS BOOLEAN) AS SMALLINT) ELSE TRY_CAST(round_even(TRY_CAST(json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a'), '$') AS DECIMAL(38,18)), 0) AS SMALLINT) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-26]
SELECT CASE json_type(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a')) WHEN 'BOOLEAN' THEN TRY_CAST(CAST(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a') AS BOOLEAN) AS TINYINT) ELSE TRY_CAST(round_even(TRY_CAST(json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a'), '$') AS DECIMAL(38,18)), 0) AS TINYINT) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-27]
SELECT CASE json_type(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a')) WHEN 'BOOLEAN' THEN TRY_CAST(CAST(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a') AS BOOLEAN) AS REAL) ELSE TRY_CAST(TRY_CAST(json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a'), '$') AS DOUBLE) AS REAL) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-28]
SELECT left(json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a'), '$'), 10) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-29]
SELECT rpad(json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a'), '$'), 5, ' ') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-30]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a[0][1].b'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-31]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$[0][1]'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-32]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$."a\"b"'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-33]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a."0"'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-34]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$.a.b.c.d.e.f'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-35]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-36]
SELECT ('[' || json_extract(TRY_CAST("t"."col_string" AS JSON), '$.a')) || ']' AS "v" FROM "default"."T_ALL_TYPES" AS "t";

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
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$."a\\b"'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-48]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_string" AS JSON), '$."a.b"'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-49]
SELECT json_extract_string(json_value(TRY_CAST("t"."col_struct_simple"."level1_col_string" AS JSON), '$.a'), '$') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-50]
SELECT ('[' || json_extract(TRY_CAST("t"."col_string" AS JSON), '$.a')) || ']' AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE json_exists("json"("t"."col_string"), '$.b');

--#[json-51]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE path 'lax $[2147483648]' is not supported yet; use a lax path with only member and [n] steps"}];

--#[json-52]
(SELECT "json"("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t") UNION ALL (SELECT "json"("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t");

--#[json-53]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MAX of a value of type JSON is not supported"}];

--#[json-54]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="A DISTINCT aggregate over a value of type JSON is not supported"}];

--#[json-55]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Comparing a value of type JSON is not supported"}];

--#[json-56]
SELECT count("json"("t"."col_string")) AS "c" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-57]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MIN of a value of type JSON is not supported"}];

--#[json-58]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="A join side with more than one FROM item, such as a FROM item after an unnested collection, is not supported yet"}];
