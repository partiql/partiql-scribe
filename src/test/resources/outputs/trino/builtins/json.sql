--#[json-00]
SELECT json_parse("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-01]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-02]
SELECT TRY_CAST(element_at(transform(ARRAY[JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a.b[0]' RETURNING DECIMAL(38,19))], ___json_number___ -> CASE WHEN abs(___json_number___ % 1) = 0.5 THEN 2 * round(___json_number___ / 2) ELSE round(___json_number___) END), 1) AS INT) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-03]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $."a b"' RETURNING BOOLEAN) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-04]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $[1].a' RETURNING DECIMAL(10,2)) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-05]
SELECT JSON_VALUE(json_format(json_parse("t"."col_string")), 'lax $.a' RETURNING DOUBLE) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-06]
SELECT JSON_QUERY(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-07]
SELECT json_parse(JSON_QUERY(json_format(json_parse("t"."col_string")), 'lax $.a' WITH UNCONDITIONAL ARRAY WRAPPER)) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-08]
SELECT element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN JSON_EXISTS(___json_text___, 'lax $.a[1]') WHEN ___json_text___ IS NOT NULL THEN false END), 1) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-09]
SELECT JSON_VALUE(json_format("i"), 'lax $.sku') AS "sku" FROM "default"."T_ALL_TYPES" AS "o" CROSS JOIN UNNEST(CAST(json_parse(JSON_QUERY(json_format(json_parse("o"."col_string")), 'lax $.items')) AS ARRAY(JSON))) AS "_i"("i");

--#[json-10]
SELECT "i" AS "v" FROM "default"."T_ALL_TYPES" AS "o" CROSS JOIN UNNEST(CAST(json_parse("o"."col_string") AS ARRAY(JSON))) AS "_i"("i");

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
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN JSON_EXISTS(___json_text___, 'lax $.b') WHEN ___json_text___ IS NOT NULL THEN false END), 1);

--#[json-23]
SELECT JSON_VALUE(element_at(transform(ARRAY[CAST(NULL AS VARCHAR)], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-24]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_char"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-25]
SELECT TRY_CAST(element_at(transform(ARRAY[JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a' RETURNING DECIMAL(38,19))], ___json_number___ -> CASE WHEN abs(___json_number___ % 1) = 0.5 THEN 2 * round(___json_number___ / 2) ELSE round(___json_number___) END), 1) AS SMALLINT) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-26]
SELECT TRY_CAST(element_at(transform(ARRAY[JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a' RETURNING DECIMAL(38,19))], ___json_number___ -> CASE WHEN abs(___json_number___ % 1) = 0.5 THEN 2 * round(___json_number___ / 2) ELSE round(___json_number___) END), 1) AS TINYINT) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-27]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a' RETURNING REAL) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-28]
SELECT CAST(JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a') AS VARCHAR(10)) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-29]
SELECT CAST(JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a') AS CHAR(5)) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-30]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a[0][1].b') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-31]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $[0][1]') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-32]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $."a""b"') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-33]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a."0"') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-34]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a.b.c.d.e.f') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-35]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-36]
SELECT JSON_QUERY(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a' WITH UNCONDITIONAL ARRAY WRAPPER) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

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
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $."a\b"') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-48]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $."a.b"') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-49]
SELECT JSON_VALUE(element_at(transform(ARRAY["t"."col_struct_simple"."level1_col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-50]
SELECT JSON_QUERY(element_at(transform(ARRAY["t"."col_string"], ___json_text___ -> CASE WHEN TRY(json_parse(___json_text___)) IS NOT NULL THEN ___json_text___ END), 1), 'lax $.a' WITH UNCONDITIONAL ARRAY WRAPPER) AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE JSON_EXISTS(json_format(json_parse("t"."col_string")), 'lax $.b');

--#[json-51]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE path 'lax $[2147483648]' is not supported yet; use a lax path with only member and [n] steps"}];

--#[json-52]
(SELECT json_parse("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t") UNION ALL (SELECT json_parse("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t");

--#[json-53]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MAX of a value of type JSON is not supported"}];

--#[json-54]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="A DISTINCT aggregate over a value of type JSON is not supported"}];

--#[json-55]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Comparing a value of type JSON is not supported"}];

--#[json-56]
SELECT count(json_parse("t"."col_string")) AS "c" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-57]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MIN of a value of type JSON is not supported"}];

--#[json-58]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="A join side with more than one FROM item, such as a FROM item after an unnested collection, is not supported yet"}];
