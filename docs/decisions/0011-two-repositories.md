# 11. Two repositories

**Date:** 1 January 2027 · **Status:** accepted

## Situation
The code could live in one repository or be split.

## Decision
One repository for the back end and one for the front end. Inside the front end, `studio` holds the screens and `store` holds the Redux state.

## Why
- It matches how the author's team works, with separate history and releases for each side.
- It keeps the API honest: the front end can rely only on what is documented.
- Splitting `studio` and `store` by folder gives the same separation of concerns as separate packages, without publishing and versioning them.

## Alternatives
- **One repository:** one commit can change both sides, which is handy for one person in a hurry. This was the first plan.
- **Three repositories, with the store on its own:** worth it only when a second app needs the same store.

## Cost
A change to the API needs two commits in the right order. Docker Compose expects the two folders side by side.
