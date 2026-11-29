CREATE TABLE users
(
    id          VARCHAR(255) NOT NULL,
    email       VARCHAR(255),
    password    VARCHAR(255),
    name        VARCHAR(255),
    phone       VARCHAR(255),
    description TEXT,
    CONSTRAINT pk_users PRIMARY KEY (id)
);
