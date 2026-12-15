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
-- Array membership in the SELECT list reads the table through a derived table (#281); the WHERE clause is kept
SELECT b, b IN T."array" AS r FROM T WHERE b > 0;

--#[in-19]
-- Only the FROM item whose array the SELECT list reads becomes a derived table (#281)
SELECT t1.b, t1.b IN t1."array" AS r, t2.a FROM T AS t1, T AS t2;

--#[in-20]
-- A FROM item that is already a subquery keeps its SQL (#281)
SELECT x.b IN x."array" AS r FROM (SELECT * FROM T) AS x;

--#[in-21]
-- A table without a known row type keeps its SQL, since its columns can't be listed (#281)
SELECT (SELECT COUNT(*) FROM T1.b AS e) AS n FROM T1;


--#[in-23]
-- Each side of a set operation is checked on its own (#281)
SELECT b IN T."array" AS r FROM T UNION ALL SELECT b IN T."array" AS r FROM T;

--#[in-24]
-- GROUP BY keeps its keys over the derived table (#281)
SELECT b, COUNT(*) AS n, b IN T."array" AS r FROM T GROUP BY b, T."array";
