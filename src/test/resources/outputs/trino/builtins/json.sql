--#[json-00]
SELECT json_parse("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-01]
SELECT JSON_VALUE("t"."col_string", 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-02]
SELECT JSON_VALUE("t"."col_string", 'lax $.a.b[0]' RETURNING INT) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-03]
SELECT JSON_VALUE("t"."col_string", 'lax $."a b"' RETURNING BOOLEAN) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-04]
SELECT JSON_VALUE("t"."col_string", 'lax $[1].a' RETURNING DECIMAL(10,2)) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-05]
SELECT JSON_VALUE(json_parse("t"."col_string"), 'lax $.a' RETURNING DOUBLE) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-06]
SELECT JSON_QUERY("t"."col_string", 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-07]
SELECT JSON_QUERY(json_parse("t"."col_string"), 'lax $.a' WITH UNCONDITIONAL ARRAY WRAPPER) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-08]
SELECT JSON_EXISTS("t"."col_string", 'lax $.a[1]') AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-09]
SELECT JSON_VALUE("i", 'lax $.sku') AS "sku" FROM "default"."T_ALL_TYPES" AS "o" CROSS JOIN UNNEST(CAST(JSON_QUERY(json_parse("o"."col_string"), 'lax $.items') AS ARRAY(JSON))) AS "_i"("i");

--#[json-10]
SELECT "i" AS "v" FROM "default"."T_ALL_TYPES" AS "o" CROSS JOIN UNNEST(CAST(json_parse("o"."col_string") AS ARRAY(JSON))) AS "_i"("i");

--#[json-11]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with the path 'strict $.a' is not supported yet: only lax mode with .member and [n] steps is"}];

--#[json-12]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with the path 'lax $.a[*]' is not supported yet: only lax mode with .member and [n] steps is"}];

--#[json-13]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with PASSING is not supported yet"}];

--#[json-14]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with DEFAULT ON EMPTY is not supported yet"}];

--#[json-15]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY ... WITH CONDITIONAL ARRAY WRAPPER is not supported yet"}];

--#[json-16]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY with OMIT QUOTES is not supported yet"}];

--#[json-17]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON(... WITH UNIQUE KEYS) is not supported yet"}];

--#[json-18]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE RETURNING DATE is not supported yet"}];

--#[json-19]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY with RETURNING is not supported yet"}];

--#[json-20]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_EXISTS with TRUE ON ERROR is not supported yet"}];

--#[json-21]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with an input of type DYNAMIC is not supported yet"}];

--#[json-22]
SELECT JSON_VALUE("t"."col_string", 'lax $.a') AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE JSON_EXISTS("t"."col_string", 'lax $.b');
