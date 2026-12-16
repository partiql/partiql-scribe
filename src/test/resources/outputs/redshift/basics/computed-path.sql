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

-- ERROR: A negative index finds no element in PartiQL, and Redshift rejects it ("array subscript must be non-negative").
--#[computed-path-15]
[ScribeException{code=INVALID_PLAN}];

--#[computed-path-16]
SELECT "T"."__scribe_value_0"["T"."b"] AS "v" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T";

-- ERROR: Redshift can't compute a value read from two FROM items in one derived table.
--#[computed-path-17]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- ERROR: Redshift can't compute a value read from an outer query's variable in a derived table.
--#[computed-path-18]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- ERROR: Grouping by the path would change a query that aggregates without GROUP BY.
--#[computed-path-19]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

--#[computed-path-20]
SELECT "T"."b", max("T"."__scribe_value_1"[0]) AS "m" FROM (SELECT "T".*, SPLIT_TO_ARRAY(CAST("T"."__scribe_value_0"[0] AS VARCHAR), ',') AS "__scribe_value_1" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T") AS "T" GROUP BY "T"."b";

--#[computed-path-21]
SELECT max("T"."__scribe_value_1"[0]) AS "m" FROM (SELECT "T".*, SPLIT_TO_ARRAY(CAST("T"."__scribe_value_0"[0] AS VARCHAR), ',') AS "__scribe_value_1" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T") AS "T";

--#[computed-path-22]
SELECT "T"."c" FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T" GROUP BY "T"."c", "T"."__scribe_value_0"[0] HAVING "T"."__scribe_value_0"[0] = 'a';

-- ERROR: PartiQL computes the value after the outer join pads t2, so it can't be computed in t2's derived table.
--#[computed-path-23]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

--#[computed-path-24]
SELECT "t1"."__scribe_value_0"[0] AS "v" FROM (SELECT "t1".*, ARRAY(1, 2) AS "__scribe_value_0" FROM "default"."T" AS "t1") AS "t1" LEFT JOIN "default"."T" AS "t2" ON "t1"."b" = "t2"."b";

--#[computed-path-25]
SELECT "t1"."b" FROM "default"."T" AS "t1" LEFT JOIN (SELECT "t2".*, SPLIT_TO_ARRAY("t2"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "t2") AS "t2" ON "t2"."__scribe_value_0"[0] = "t1"."c";

-- ERROR: The value holds an aggregate, which can't be computed before grouping.
--#[computed-path-26]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- ERROR: The value holds a window function, which can't be computed in a derived table of the FROM item.
--#[computed-path-27]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- ERROR: The value holds a subquery.
--#[computed-path-28]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- ERROR: The value reads an unnested element, whose FROM item reads another item's array.
--#[computed-path-29]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- ERROR: ORDER BY over a set operation has no FROM item of its own to read the value through.
--#[computed-path-30]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];
