--#[in-00]
SELECT * FROM T WHERE b IN (1, 2);

--#[in-01]
SELECT * FROM T WHERE b IN [1, 2];

--#[in-02]
SELECT * FROM T WHERE b IN << 1, 2 >>;

--#[in-03]
SELECT * FROM T WHERE b NOT IN (1, 2);

--#[in-04]
SELECT * FROM T WHERE b NOT IN [1, 2];

--#[in-05]
SELECT * FROM T WHERE b NOT IN << 1, 2 >>;

--#[in-06]
SELECT * FROM T WHERE (b, c) IN ((1, 'hello'), (2, 'world'));

--#[in-07]
SELECT * FROM T WHERE (b, c) NOT IN ((1, 'hello'), (2, 'world'));

-- Array-column membership: RHS is a runtime array value (a column), not a literal list or subquery.
-- SQL `IN` only accepts a value list or subquery, so targets rewrite this to their array-membership function.
--#[in-08]
SELECT * FROM T WHERE b IN T."array";

-- Negated array-column membership. (PartiQL's grammar only accepts `NOT IN` before a value list or subquery, so the
-- negation of array membership is written as `NOT (<value> IN <array>)`.)
--#[in-09]
SELECT * FROM T WHERE NOT (b IN T."array");

-- Subquery membership: RHS is a subquery. Native `IN (<subquery>)` / `NOT IN (<subquery>)` is preserved.
--#[in-10]
SELECT * FROM T WHERE b IN (SELECT T.b FROM T);

--#[in-11]
SELECT * FROM T WHERE b NOT IN (SELECT T.b FROM T);

--#[in-12]
-- IN with a NULL element and no match is NULL (#197)
SELECT b IN << 1, NULL >> AS r FROM T;

--#[in-13]
-- NOT IN with a NULL element and no match is NULL (#197)
SELECT b NOT IN << 1, NULL >> AS r FROM T;

--#[in-14]
-- IN an empty bag
SELECT b FROM T WHERE b IN << >>;

--#[in-15]
-- NOT IN an empty bag
SELECT b FROM T WHERE b NOT IN << >>;

--#[in-16]
-- NULL IN an empty bag is false, so NOT IN keeps the row (PartiQL: true)
SELECT b, NULL NOT IN << >> AS r FROM T;

--#[in-17]
-- A NULL value NOT IN an array column: true for an empty array, otherwise NULL or false
SELECT b, CAST(NULL AS INT) NOT IN T."array" AS r FROM T;

--#[in-18]
-- Array membership in the SELECT list has no subquery, so a Glue Data Catalog view accepts it (#281)
SELECT b, b IN T."array" AS r FROM T WHERE b > 0;

--#[in-19]
-- Array membership in the SELECT list of a join
SELECT t1.b, t1.b IN t1."array" AS r, t2.a FROM T AS t1, T AS t2;

--#[in-20]
-- Array membership over a FROM subquery
SELECT x.b IN x."array" AS r FROM (SELECT * FROM T) AS x;

--#[in-21]
-- Array membership on each side of a set operation
SELECT b IN T."array" AS r FROM T UNION ALL SELECT b IN T."array" AS r FROM T;

--#[in-22]
-- Array membership with GROUP BY
SELECT b, COUNT(*) AS n, b IN T."array" AS r FROM T GROUP BY b, T."array";

--#[in-23]
-- Array membership in ORDER BY
SELECT b FROM T ORDER BY b IN T."array";

--#[in-24]
-- Array membership against an array expression that is not a column. Before, this shape lost the NULL result for a
-- null element.
SELECT b IN COALESCE(T."array", T."array") AS r FROM T;

--#[in-25]
-- Array membership against an array expression that holds another membership check keeps one array_contains
SELECT b IN CASE WHEN b IN T."array" THEN T."array" ELSE T."array" END AS r FROM T;
