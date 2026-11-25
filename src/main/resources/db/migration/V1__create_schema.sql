-- People. There is no API to manage them; V2 seeds a few fixed examples.
create table school (
    id   uuid primary key,
    name varchar(100) not null
);

create table teacher (
    id        uuid primary key,
    school_id uuid         not null references school (id),
    name      varchar(100) not null
);

create table parent (
    id   uuid primary key,
    name varchar(100) not null
);

create table child (
    id   uuid primary key,
    name varchar(100) not null
);

-- A child can have more than one parent, and more than one teacher.
create table child_parent (
    child_id  uuid not null references child (id),
    parent_id uuid not null references parent (id),
    primary key (child_id, parent_id)
);

create table teacher_child (
    teacher_id uuid not null references teacher (id),
    child_id   uuid not null references child (id),
    primary key (teacher_id, child_id)
);

-- A conference evening of a school. All teachers share its time grid.
create table conference_evening (
    id           uuid primary key,
    school_id    uuid        not null references school (id),
    evening_date date        not null,
    start_time   time        not null,
    end_time     time        not null,
    slot_minutes integer     not null check (slot_minutes between 5 and 60),
    created_by   uuid        not null references teacher (id),
    created_at   timestamptz not null default now(),
    check (end_time > start_time)
);

-- One conversation slot of one teacher. `booked` counts the bookings of the slot and is only changed together
-- with the booking itself, inside one transaction. The check constraints are the last line of defence against
-- overbooking.
create table time_slot (
    id         uuid primary key,
    evening_id uuid    not null references conference_evening (id),
    teacher_id uuid    not null references teacher (id),
    start_time time    not null,
    end_time   time    not null,
    capacity   integer not null check (capacity >= 0),
    booked     integer not null default 0,
    check (booked between 0 and capacity),
    constraint uq_time_slot_teacher_start unique (evening_id, teacher_id, start_time)
);

create table booking (
    id         uuid primary key,
    evening_id uuid        not null references conference_evening (id),
    slot_id    uuid        not null references time_slot (id),
    teacher_id uuid        not null references teacher (id),
    child_id   uuid        not null references child (id),
    slot_start time        not null,
    booked_by  uuid        not null references parent (id),
    created_at timestamptz not null default now(),
    -- one conversation per child with each teacher
    constraint uq_booking_teacher_child unique (evening_id, teacher_id, child_id),
    -- a child cannot be in two conversations at the same time
    constraint uq_booking_child_start unique (evening_id, child_id, slot_start)
);
