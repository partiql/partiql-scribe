--#[computed-path-00]
SELECT "T"."array"[1] AS "v" FROM "default"."T" AS "T";

--#[computed-path-01]
SELECT "T"."__scribe_value_0"[1] AS "v" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T";

--#[computed-path-02]
SELECT "T"."__scribe_value_0"[0] AS "v" FROM (SELECT "T".*, CASE WHEN "T"."a" THEN "T"."array" ELSE "T"."array" END AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T";

--#[computed-path-03]
SELECT "T"."__scribe_value_0"[0] AS "v" FROM (SELECT "T".*, COALESCE("T"."array", ARRAY(1)) AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T";

--#[computed-path-04]
SELECT "T"."__scribe_value_0"[1] AS "v" FROM (SELECT "T".*, ARRAY(1, 2, 3) AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T";

--#[computed-path-05]
SELECT "T"."c" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T" WHERE "T"."__scribe_value_0"[0] = 'a';

--#[computed-path-06]
SELECT "T"."c" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T" ORDER BY "T"."__scribe_value_0"[0] ASC NULLS LAST;

--#[computed-path-07]
SELECT "T"."__scribe_value_0"[0] AS "k", count(1) AS "n" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T" GROUP BY "T"."__scribe_value_0"[0];

--#[computed-path-08]
SELECT "T"."__scribe_value_0"[0] AS "k" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T" GROUP BY "T"."c", "T"."__scribe_value_0"[0];

--#[computed-path-09]
SELECT max("T"."__scribe_value_0"[0]) AS "m" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T";

--#[computed-path-10]
SELECT "t1"."b" FROM "default"."T" AS "t1" INNER JOIN (SELECT "t2".*, SPLIT_TO_ARRAY("t2"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "t2") AS "t2" ON "t2"."__scribe_value_0"[0] = "t1"."c";

--#[computed-path-11]
SELECT "T"."__scribe_value_1"[1] AS "v" FROM (SELECT "T".*, SPLIT_TO_ARRAY(CAST("T"."__scribe_value_0"[0] AS VARCHAR), ',') AS "__scribe_value_1" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T") AS "T";

--#[computed-path-12]
SELECT "T"."__scribe_value_0"[0]."k" AS "v" FROM (SELECT "T".*, ARRAY(OBJECT('k', "T"."b")) AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T";

--#[computed-path-13]
SELECT UPPER(CAST("T"."__scribe_value_0"[0] AS VARCHAR)) AS "v" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T";

--#[computed-path-14]
SELECT "x"."v" FROM (SELECT "T"."__scribe_value_0"[0] AS "v" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T") AS "x";

--#[computed-path-15]
[ScribeException{code=INVALID_PLAN}];

--#[computed-path-16]
SELECT "T"."__scribe_value_0"["T"."b"] AS "v" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T";

--#[computed-path-17]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

--#[computed-path-18]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

--#[computed-path-19]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];
