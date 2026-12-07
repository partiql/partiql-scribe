--#[json-00]
SELECT JSON_PARSE("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-01]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-02]
SELECT CASE WHEN JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', true), 0, true) ~ '^-?0*[0-9]{1,37}(\\.[0-9]+)?$' THEN TRY_CAST(ROUND(CAST(REGEXP_REPLACE(REGEXP_REPLACE(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', true), 0, true), '^(-?[0-9]*[02468])\\.50*$', '\\1'), '^(-?[0-9]+\\.[0-9]{1})[0-9]+$', '\\1') AS DECIMAL(38,1))) AS INT) WHEN JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', true), 0, true) ~ '^-?[0-9]+(\\.[0-9]+)?[eE][-+]?[0-9]+$' THEN TRY_CAST(TRUNC(TRY_CAST(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', true), 0, true) AS DOUBLE PRECISION)) AS INT) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-03]
SELECT CASE LOWER(trim(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a b', true))) WHEN 'true' THEN true WHEN 'false' THEN false ELSE TRY_CAST(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a b', true) AS DOUBLE PRECISION) <> 0 END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-04]
SELECT CASE WHEN ABS(TRY_CAST(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 1, true), 'a', true) AS DOUBLE PRECISION)) < CAST(99999999.995 AS DOUBLE PRECISION) THEN CASE WHEN ABS(TRY_CAST(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 1, true), 'a', true) AS DOUBLE PRECISION)) < CAST(0.005 AS DOUBLE PRECISION) THEN CAST(0 AS DECIMAL(10,2)) WHEN JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 1, true), 'a', true) ~ '^-?[0-9]+(\\.[0-9]+)?$' THEN TRY_CAST(REGEXP_REPLACE(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 1, true), 'a', true), '^(-?[0-9]+\\.[0-9]{3})[0-9]+$', '\\1') AS DECIMAL(10,2)) ELSE TRY_CAST(TRY_CAST(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 1, true), 'a', true) AS DOUBLE PRECISION) AS DECIMAL(10,2)) END END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-05]
SELECT TRY_CAST(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true) AS DOUBLE PRECISION) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-06]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR CAN_JSON_PARSE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) ELSE ('"' || JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) || '"' END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-07]
SELECT JSON_PARSE(('[' || CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true)) OR CAN_JSON_PARSE(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true)) THEN JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true) ELSE ('"' || JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true)) || '"' END) || ']') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-08]
SELECT CASE WHEN "t"."col_string" IS NULL THEN NULL ELSE JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), 1, true) IS NOT NULL END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-09]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE("i"), 'sku', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE("i"), 'sku', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE("i"), 'sku', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "sku" FROM (SELECT "o".*, JSON_PARSE(CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("o"."col_string")), 'items', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("o"."col_string")), 'items', true)) OR CAN_JSON_PARSE(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("o"."col_string")), 'items', true)) THEN JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("o"."col_string")), 'items', true) ELSE ('"' || JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("o"."col_string")), 'items', true)) || '"' END) AS "__scribe_json_i" FROM "default"."T_ALL_TYPES" AS "o") AS "o" INNER JOIN "o"."__scribe_json_i" AS "i" ON true;

--#[json-10]
SELECT "i" AS "v" FROM (SELECT "o".*, JSON_PARSE("o"."col_string") AS "__scribe_json_i" FROM "default"."T_ALL_TYPES" AS "o") AS "o" INNER JOIN "o"."__scribe_json_i" AS "i" ON true;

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
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE CASE WHEN "t"."col_string" IS NULL THEN NULL ELSE JSON_EXTRACT_PATH_TEXT("t"."col_string", 'b', true) IS NOT NULL END;

--#[json-23]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(CAST(NULL AS VARCHAR), 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(CAST(NULL AS VARCHAR), 'a', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT(CAST(NULL AS VARCHAR), 'a', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-24]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_char", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_char", 'a', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_char", 'a', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-25]
SELECT CASE WHEN JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) ~ '^-?0*[0-9]{1,37}(\\.[0-9]+)?$' THEN TRY_CAST(ROUND(CAST(REGEXP_REPLACE(REGEXP_REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), '^(-?[0-9]*[02468])\\.50*$', '\\1'), '^(-?[0-9]+\\.[0-9]{1})[0-9]+$', '\\1') AS DECIMAL(38,1))) AS SMALLINT) WHEN JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) ~ '^-?[0-9]+(\\.[0-9]+)?[eE][-+]?[0-9]+$' THEN TRY_CAST(TRUNC(TRY_CAST(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) AS DOUBLE PRECISION)) AS SMALLINT) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-26]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE RETURNING TINYINT is not supported for Redshift, which has no TINYINT type"}];

--#[json-27]
SELECT TRY_CAST(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) AS REAL) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-28]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN NULL ELSE TRY_CAST(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') AS VARCHAR(10)) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-29]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN NULL ELSE TRY_CAST(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') AS CHAR(5)) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-30]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), 0, true), 1, true), 'b', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), 0, true), 1, true), 'b', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), 0, true), 1, true), 'b', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-31]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 0, true), 1, true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 0, true), 1, true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_ARRAY_ELEMENT_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 0, true), 1, true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-32]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a"b', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a"b', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a"b', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-33]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), '0', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), '0', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), '0', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-34]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', 'c', 'd', 'e', true), 'f', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', 'c', 'd', 'e', true), 'f', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', 'c', 'd', 'e', true), 'f', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-35]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="A JSON path with no steps ('lax $') is not supported for Redshift"}];

--#[json-36]
SELECT ('[' || CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR CAN_JSON_PARSE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) ELSE ('"' || JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) || '"' END) || ']' AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-37]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY EMPTY ARRAY ON EMPTY is not supported yet"}];

--#[json-38]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE DEFAULT ON ERROR is not supported yet"}];

--#[json-39]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_EXISTS UNKNOWN ON ERROR is not supported yet"}];

--#[json-40]
[ScribeException{code=UNSUPPORTED_OPERATION, message="Redshift does not support lateral correlated subqueries"}];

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
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a\\b', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a\\b', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a\\b', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-48]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a.b', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a.b', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a.b', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-49]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(CAST("t"."col_struct_simple"."level1_col_string" AS VARCHAR), 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(CAST("t"."col_struct_simple"."level1_col_string" AS VARCHAR), 'a', true)) THEN NULL ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT(CAST("t"."col_struct_simple"."level1_col_string" AS VARCHAR), 'a', true), '\\\\', CHR(1)), '\\"', CHR(34)), '\\b', CHR(8)), '\\f', CHR(12)), '\\n', CHR(10)), '\\r', CHR(13)), '\\t', CHR(9)), CHR(1), '\\') END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-50]
SELECT ('[' || CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR CAN_JSON_PARSE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) ELSE ('"' || JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) || '"' END) || ']' AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE CASE WHEN JSON_SERIALIZE(JSON_PARSE("t"."col_string")) IS NULL THEN NULL ELSE JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'b', true) IS NOT NULL END;

--#[json-51]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE path 'lax $[2147483648]' is not supported yet; use a lax path with only member and [n] steps"}];

--#[json-52]
(SELECT JSON_PARSE("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t") UNION ALL (SELECT JSON_PARSE("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t");

--#[json-53]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MAX of a value of type JSON is not supported"}];

--#[json-54]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="A DISTINCT aggregate over a value of type JSON is not supported"}];

--#[json-55]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Comparing a value of type JSON is not supported"}];

--#[json-56]
SELECT count(JSON_PARSE("t"."col_string")) AS "c" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-57]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MIN of a value of type JSON is not supported"}];

--#[json-58]
SELECT "x"."col_string" AS "s" FROM (SELECT "o".*, JSON_PARSE("o"."col_string") AS "__scribe_json_i" FROM "default"."T_ALL_TYPES" AS "o") AS "o" INNER JOIN "o"."__scribe_json_i" AS "i" ON true INNER JOIN "default"."T_ALL_TYPES" AS "x" ON true;
