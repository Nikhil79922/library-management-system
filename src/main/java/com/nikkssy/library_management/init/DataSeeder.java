package com.nikkssy.library_management.init;

import com.nikkssy.library_management.entity.Book;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.FinePayment;
import com.nikkssy.library_management.entity.Genre;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.PaymentRefund;
import com.nikkssy.library_management.entity.Subscription;
import com.nikkssy.library_management.entity.SubscriptionPlan;
import com.nikkssy.library_management.entity.UserAuthProvider;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.AuthProvider;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.entity.enums.BookLoanType;
import com.nikkssy.library_management.entity.enums.FineSettlementSource;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.FineType;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.enums.PaymentType;
import com.nikkssy.library_management.entity.enums.RefundMethod;
import com.nikkssy.library_management.entity.enums.RefundStatus;
import com.nikkssy.library_management.entity.enums.Role;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Seeds the database with realistic, internally consistent demo data.
 *
 * Enable with:   app.seed.enabled=true
 * Re-seed with:  app.seed.enabled=true  app.seed.reset=true   (removes previously seeded rows first)
 *
 * Everything goes through the real entities, so every validation rule, DB constraint and
 * stock count (totalCopies / availableCopies) stays consistent. The random generator uses a
 * fixed seed, so the data is the same on every run (only dates move with "today").
 *
 * Seeded users share the e-mail domain @seed.example.com. That is how reset finds them.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DataSeeder implements ApplicationRunner {

    private static final String SEED_DOMAIN = "@seed.example.com";
    private static final String MEMBER_PASSWORD = "Password@123";
    private static final String ADMIN_PASSWORD = "Admin@12345";
    private static final String COVER_PREFIX = "https://picsum.photos/seed/";

    // Same policy as FineServiceImpl
    private static final BigDecimal FINE_PER_DAY = new BigDecimal("5.00");
    private static final BigDecimal MAX_OVERDUE_FINE = new BigDecimal("500.00");
    private static final int MAX_RENEWALS = 2;
    private static final int RENEWAL_DAYS = 7;

    private final EntityManager em;
    private final PasswordEncoder passwordEncoder;
    private final PlatformTransactionManager transactionManager;

    @Value("${app.seed.reset:false}")
    private boolean reset;

    private final Random rnd = new Random(20261211L);
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    // ---------- working state (rebuilt on every run) ----------
    private final Map<String, Genre> genres = new LinkedHashMap<>();
    private final List<SubscriptionPlan> plans = new ArrayList<>();
    private final List<BookState> books = new ArrayList<>();
    private final List<Member> members = new ArrayList<>();
    private final List<FineBundle> onlineBundles = new ArrayList<>();
    private final List<FineBundle> deskBundles = new ArrayList<>();
    private Users admin;
    private int sequence = 0;

    private enum Kind {
        ACTIVE, DEMO_MEMBER, DEMO_OVERDUE, DEMO_FINES, DEMO_EXPIRED, DEMO_NOSUB,
        DEMO_DISABLED, DEMO_PENDING, EXPIRED_INACTIVE, PENDING_SUB, CANCELLED_SUB, NO_SUB
    }

    private enum Outcome { ONTIME, LATE, LOST, DAMAGED }

    private enum Settle { MIX, PENDING, PARTIAL }

    private static final class BookState {
        final Book book;
        int total;
        int available;

        BookState(Book book, int total) {
            this.book = book;
            this.total = total;
            this.available = total;
        }
    }

    private static final class Member {
        final Users user;
        final Kind kind;
        SubscriptionPlan plan;
        Subscription subscription;
        Instant subStart;
        Instant subEnd;
        int activeCount = 0;
        final Set<Long> activeBookIds = new HashSet<>();

        Member(Users user, Kind kind) {
            this.user = user;
            this.kind = kind;
        }

        boolean hasWindow() {
            return subStart != null && subEnd != null;
        }
    }

    private static final class FineBundle {
        final Fine fine;
        final FinePayment finePayment;
        final Payment payment;

        FineBundle(Fine fine, FinePayment finePayment, Payment payment) {
            this.fine = fine;
            this.finePayment = finePayment;
            this.payment = payment;
        }
    }

    // =========================================================
    // ENTRY POINT
    // =========================================================

    @Override
    public void run(ApplicationArguments args) {

        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        if (reset) {
            tx.executeWithoutResult(status -> resetSeedData());
            log.info("Seed data removed");
        }

        Boolean alreadySeeded = tx.execute(status ->
                em.createQuery("""
                    SELECT COUNT(u)
                    FROM Users u
                    WHERE u.email LIKE :pattern
                    """, Long.class)
                        .setParameter("pattern", "%" + SEED_DOMAIN)
                        .getSingleResult() > 0
        );

        if (Boolean.TRUE.equals(alreadySeeded)) {
            log.info("Seed data already present. Skipping (use app.seed.reset=true to rebuild).");
            return;
        }

        tx.executeWithoutResult(status -> seed());
    }

    private void seed() {

        log.info("Seeding demo data...");

        String memberHash = passwordEncoder.encode(MEMBER_PASSWORD);
        String adminHash = passwordEncoder.encode(ADMIN_PASSWORD);

        seedGenres();
        seedPlans();
        seedStaff(adminHash);
        seedBooks();
        seedMembers(memberHash);
        em.flush();

        seedSubscriptions();
        em.flush();

        seedHistory();
        em.flush();

        seedActiveLoans();
        em.flush();

        seedRefunds();
        syncBookStock();
        em.flush();

        log.info("Seed complete: {} genres, {} plans, {} books, {} members",
                genres.size(), plans.size(), books.size(), members.size());
        log.info("Admin login:  admin / {}   |   Member login: demo_member / {}", ADMIN_PASSWORD, MEMBER_PASSWORD);
    }

    // =========================================================
    // GENRES
    // =========================================================

    private void seedGenres() {

        // parent code, parent name, description, then sub-genre code:name pairs
        String[][] tree = {
                {"FICTION", "Fiction", "Novels and stories from literary to historical",
                        "LITERARY:Literary Fiction", "CLASSICS:Classics", "HISTORICAL-FICTION:Historical Fiction"},
                {"MYSTERY", "Mystery and Suspense", "Whodunits, crime and page-turners",
                        "CRIME:Crime", "THRILLER:Thriller"},
                {"SCIFI-FANTASY", "Science Fiction and Fantasy", "Imagined worlds and futures",
                        "SCIENCE-FICTION:Science Fiction", "FANTASY:Fantasy"},
                {"NON-FICTION", "Non-Fiction", "Real people, real events, real ideas",
                        "BIOGRAPHY:Biography and Memoir", "HISTORY:History", "ESSAYS:Essays"},
                {"SCIENCE-TECH", "Science and Technology", "Computing, physics and mathematics",
                        "COMPUTER-SCIENCE:Computer Science", "PHYSICS:Physics and Cosmos", "MATHEMATICS:Mathematics"},
                {"BUSINESS-LIFE", "Business and Self-Help", "Work, money and personal growth",
                        "BUSINESS:Business", "SELF-HELP:Self-Help", "FINANCE:Personal Finance"},
                {"PHILOSOPHY-FAITH", "Philosophy and Spirituality", "Big questions and inner life",
                        "PHILOSOPHY:Philosophy", "SPIRITUALITY:Spirituality"},
                {"KIDS-YA", "Children and Young Adult", "Books for younger readers",
                        "CHILDRENS:Children's Books", "YOUNG-ADULT:Young Adult"}
        };

        int order = 1;

        for (String[] row : tree) {

            Genre parent = new Genre();
            parent.setCode(row[0]);
            parent.setName(row[1]);
            parent.setDescription(row[2]);
            parent.setDisplayOrder(order++);
            parent.setActive(true);
            em.persist(parent);
            genres.put(row[0], parent);

            int subOrder = 1;
            for (int i = 3; i < row.length; i++) {
                String[] parts = row[i].split(":");

                Genre child = new Genre();
                child.setCode(parts[0]);
                child.setName(parts[1]);
                child.setDescription(parts[1] + " titles");
                child.setDisplayOrder(subOrder++);
                child.setActive(true);
                child.setParentGenre(parent);
                em.persist(child);
                parent.getSubGenres().add(child);
                genres.put(parts[0], child);
            }
        }
    }

    // =========================================================
    // PLANS
    // =========================================================

    private void seedPlans() {

        // code, name, description, days, price, maxBooks, maxDaysPerBook, featured, badge, active
        Object[][] rows = {
                {"BASIC-30", "Basic Monthly", "Borrow up to 2 books for a month", 30, "199.00", 2, 14, false, null, true},
                {"STANDARD-90", "Standard Quarterly", "Borrow up to 4 books for three months", 90, "499.00", 4, 21, true, "Most popular", true},
                {"PREMIUM-365", "Premium Annual", "Borrow up to 8 books for a full year", 365, "1499.00", 8, 30, true, "Best value", true},
                {"STUDENT-180", "Student Half-Year", "Discounted plan for students", 180, "299.00", 3, 21, false, "Student", true},
                {"LEGACY-30", "Legacy Monthly", "Retired plan kept for old records", 30, "149.00", 2, 14, false, null, false}
        };

        int order = 1;

        for (Object[] r : rows) {
            SubscriptionPlan plan = new SubscriptionPlan();
            plan.setPlanCode((String) r[0]);
            plan.setName((String) r[1]);
            plan.setDescription((String) r[2]);
            plan.setDurationDays((Integer) r[3]);
            plan.setPrice(new BigDecimal((String) r[4]));
            plan.setCurrency("INR");
            plan.setMaxBooksAllowed((Integer) r[5]);
            plan.setMaxDaysPerBook((Integer) r[6]);
            plan.setDisplayOrder(order++);
            plan.setFeatured((Boolean) r[7]);
            plan.setBadgeText((String) r[8]);
            plan.setActive((Boolean) r[9]);
            plan.setAdminNotes("Seeded demo plan");
            em.persist(plan);
            plans.add(plan);
        }
    }

    private SubscriptionPlan plan(String code) {
        return plans.stream()
                .filter(p -> p.getPlanCode().equals(code))
                .findFirst()
                .orElseThrow();
    }

    private SubscriptionPlan randomActivePlan() {
        int r = rnd.nextInt(100);
        if (r < 15) return plan("BASIC-30");
        if (r < 55) return plan("STANDARD-90");
        if (r < 95) return plan("PREMIUM-365");
        return plan("STUDENT-180");
    }

    // =========================================================
    // USERS
    // =========================================================


    private void seedStaff(String adminHash) {

        admin = findOrCreateStaff(
                "admin",
                "System Admin",
                Role.ADMIN,
                adminHash
        );

        findOrCreateStaff(
                "librarian",
                "Meera Librarian",
                Role.LIBRARIAN,
                adminHash
        );
    }

    private Users findOrCreateStaff(
            String username,
            String fullName,
            Role expectedRole,
            String passwordHash
    ) {

        List<Users> matches = em.createQuery("""
            SELECT u
            FROM Users u
            WHERE u.username = :username
               OR u.email = :email
            """, Users.class)
                .setParameter("username", username)
                .setParameter("email", username + SEED_DOMAIN)
                .getResultList();

        if (matches.size() > 1) {
            throw new IllegalStateException(
                    "Multiple users match staff identity: " + username
            );
        }

        if (!matches.isEmpty()) {

            Users existing = matches.get(0);

            if (existing.getRole() != expectedRole) {
                throw new IllegalStateException(
                        "Existing user '" + username
                                + "' has role " + existing.getRole()
                                + ", expected " + expectedRole
                );
            }

            if (!existing.getEnabled()) {
                throw new IllegalStateException(
                        "Existing staff user '" + username + "' is disabled"
                );
            }

            log.info("Reusing existing staff account: {}", username);

            return existing;
        }

        return newUser(
                username,
                fullName,
                expectedRole,
                true,
                passwordHash
        );
    }


    private static final String[] FIRST_NAMES = {
            "Aarav", "Vivaan", "Aditya", "Arjun", "Rohan", "Ishaan", "Kabir", "Reyansh", "Krishna", "Dhruv",
            "Ananya", "Diya", "Isha", "Kavya", "Meera", "Naina", "Priya", "Riya", "Saanvi", "Tara",
            "Neel", "Om", "Parth", "Rahul", "Sameer", "Varun", "Yash", "Zoya", "Aisha", "Bhavna",
            "Chirag", "Deepa", "Esha", "Farhan", "Gauri", "Harsh", "Ira", "Jay", "Kiran", "Lata"
    };

    private static final String[] LAST_NAMES = {
            "Sharma", "Patel", "Mehta", "Iyer", "Reddy", "Nair", "Gupta", "Singh", "Joshi", "Desai",
            "Kapoor", "Menon", "Bose", "Chopra", "Shah"
    };

    private void seedMembers(String memberHash) {

        // Named accounts for the demo
        addMember("demo_member", "Demo Member", Kind.DEMO_MEMBER, true, memberHash);
        addMember("demo_overdue", "Demo Overdue", Kind.DEMO_OVERDUE, true, memberHash);
        addMember("demo_fines", "Demo Fines", Kind.DEMO_FINES, true, memberHash);
        addMember("demo_expired", "Demo Expired", Kind.DEMO_EXPIRED, true, memberHash);
        addMember("demo_nosub", "Demo NoSubscription", Kind.DEMO_NOSUB, true, memberHash);
        addMember("demo_disabled", "Demo Disabled", Kind.DEMO_DISABLED, false, memberHash);
        addMember("demo_pending", "Demo PendingPayment", Kind.DEMO_PENDING, true, memberHash);

        // 36 regular members: 28 active, 3 expired, 1 pending, 1 cancelled, 3 without a plan
        for (int i = 0; i < 36; i++) {

            String first = FIRST_NAMES[i];
            String last = LAST_NAMES[(i * 7) % LAST_NAMES.length];
            String username = first.toLowerCase() + String.format("%02d", i + 1);

            Kind kind;
            if (i < 28) kind = Kind.ACTIVE;
            else if (i < 31) kind = Kind.EXPIRED_INACTIVE;
            else if (i == 31) kind = Kind.PENDING_SUB;
            else if (i == 32) kind = Kind.CANCELLED_SUB;
            else kind = Kind.NO_SUB;

            addMember(username, first + " " + last, kind, true, memberHash);
        }
    }

    private void addMember(String username, String fullName, Kind kind, boolean enabled, String hash) {
        Users user = newUser(username, fullName, Role.USER, enabled, hash);
        members.add(new Member(user, kind));
    }

    private Users newUser(String username, String fullName, Role role, boolean enabled, String hash) {

        sequence++;

        Users user = new Users();
        user.setFullName(fullName);
        user.setUsername(username);
        user.setEmail(username + SEED_DOMAIN);
        user.setPassword(hash);
        user.setPasswordChangedAt(now);
        user.setPhone("9" + String.format("%09d", 100_000_000 + sequence * 7_919));
        user.setCountryCode("+91");
        user.setCountry("India");
        user.setCountrySortCode("IN");
        user.setEnabled(enabled);
        user.setRole(role);
        user.setEmailVerified(true);
        user.setPhoneVerified(sequence % 5 != 0);

        // Local sign-in record. Remove this block if your login does not read user_auth_providers.
        UserAuthProvider provider = new UserAuthProvider();
        provider.setProvider(AuthProvider.LOCAL);
        provider.setProviderId(user.getEmail());
        user.addAuthProvider(provider);

        em.persist(user);
        return user;
    }

    // =========================================================
    // BOOKS
    // =========================================================

    // title | author | sub-genre code | publication year
    private static final String[] CATALOGUE = {
            "The Kite Runner|Khaled Hosseini|LITERARY|2003",
            "Life of Pi|Yann Martel|LITERARY|2001",
            "The God of Small Things|Arundhati Roy|LITERARY|1997",
            "A Suitable Boy|Vikram Seth|LITERARY|1993",
            "The Alchemist|Paulo Coelho|LITERARY|1988",
            "Midnight's Children|Salman Rushdie|LITERARY|1981",
            "The White Tiger|Aravind Adiga|LITERARY|2008",
            "Pride and Prejudice|Jane Austen|CLASSICS|1813",
            "To Kill a Mockingbird|Harper Lee|CLASSICS|1960",
            "The Great Gatsby|F. Scott Fitzgerald|CLASSICS|1925",
            "Jane Eyre|Charlotte Bronte|CLASSICS|1847",
            "Wuthering Heights|Emily Bronte|CLASSICS|1847",
            "Great Expectations|Charles Dickens|CLASSICS|1861",
            "Crime and Punishment|Fyodor Dostoevsky|CLASSICS|1866",
            "Animal Farm|George Orwell|CLASSICS|1945",
            "The Catcher in the Rye|J. D. Salinger|CLASSICS|1951",
            "Frankenstein|Mary Shelley|CLASSICS|1818",
            "The Book Thief|Markus Zusak|HISTORICAL-FICTION|2005",
            "All the Light We Cannot See|Anthony Doerr|HISTORICAL-FICTION|2014",
            "Wolf Hall|Hilary Mantel|HISTORICAL-FICTION|2009",
            "The Pillars of the Earth|Ken Follett|HISTORICAL-FICTION|1989",
            "Shantaram|Gregory David Roberts|HISTORICAL-FICTION|2003",
            "The Girl with the Dragon Tattoo|Stieg Larsson|CRIME|2005",
            "Gone Girl|Gillian Flynn|CRIME|2012",
            "And Then There Were None|Agatha Christie|CRIME|1939",
            "The Murder of Roger Ackroyd|Agatha Christie|CRIME|1926",
            "The Hound of the Baskervilles|Arthur Conan Doyle|CRIME|1902",
            "Big Little Lies|Liane Moriarty|CRIME|2014",
            "The Da Vinci Code|Dan Brown|THRILLER|2003",
            "Angels and Demons|Dan Brown|THRILLER|2000",
            "The Silent Patient|Alex Michaelides|THRILLER|2019",
            "Rebecca|Daphne du Maurier|THRILLER|1938",
            "The Day of the Jackal|Frederick Forsyth|THRILLER|1971",
            "Dune|Frank Herbert|SCIENCE-FICTION|1965",
            "Foundation|Isaac Asimov|SCIENCE-FICTION|1951",
            "Neuromancer|William Gibson|SCIENCE-FICTION|1984",
            "The Martian|Andy Weir|SCIENCE-FICTION|2011",
            "Brave New World|Aldous Huxley|SCIENCE-FICTION|1932",
            "Ender's Game|Orson Scott Card|SCIENCE-FICTION|1985",
            "The Left Hand of Darkness|Ursula K. Le Guin|SCIENCE-FICTION|1969",
            "Ready Player One|Ernest Cline|SCIENCE-FICTION|2011",
            "The Hobbit|J. R. R. Tolkien|FANTASY|1937",
            "The Fellowship of the Ring|J. R. R. Tolkien|FANTASY|1954",
            "Harry Potter and the Philosopher's Stone|J. K. Rowling|FANTASY|1997",
            "A Game of Thrones|George R. R. Martin|FANTASY|1996",
            "The Name of the Wind|Patrick Rothfuss|FANTASY|2007",
            "American Gods|Neil Gaiman|FANTASY|2001",
            "The Lion, the Witch and the Wardrobe|C. S. Lewis|FANTASY|1950",
            "Wings of Fire|A. P. J. Abdul Kalam|BIOGRAPHY|1999",
            "The Story of My Experiments with Truth|M. K. Gandhi|BIOGRAPHY|1927",
            "Steve Jobs|Walter Isaacson|BIOGRAPHY|2011",
            "Long Walk to Freedom|Nelson Mandela|BIOGRAPHY|1994",
            "Becoming|Michelle Obama|BIOGRAPHY|2018",
            "The Diary of a Young Girl|Anne Frank|BIOGRAPHY|1947",
            "Educated|Tara Westover|BIOGRAPHY|2018",
            "Elon Musk|Walter Isaacson|BIOGRAPHY|2023",
            "Sapiens|Yuval Noah Harari|HISTORY|2011",
            "Guns, Germs, and Steel|Jared Diamond|HISTORY|1997",
            "The Discovery of India|Jawaharlal Nehru|HISTORY|1946",
            "India After Gandhi|Ramachandra Guha|HISTORY|2007",
            "A People's History of the United States|Howard Zinn|HISTORY|1980",
            "The Silk Roads|Peter Frankopan|HISTORY|2015",
            "An Era of Darkness|Shashi Tharoor|HISTORY|2016",
            "Why I Write|George Orwell|ESSAYS|1946",
            "Letters to a Young Poet|Rainer Maria Rilke|ESSAYS|1929",
            "A Room of One's Own|Virginia Woolf|ESSAYS|1929",
            "Notes of a Native Son|James Baldwin|ESSAYS|1955",
            "Bad Feminist|Roxane Gay|ESSAYS|2014",
            "Clean Code|Robert C. Martin|COMPUTER-SCIENCE|2008",
            "The Pragmatic Programmer|Andrew Hunt and David Thomas|COMPUTER-SCIENCE|1999",
            "Design Patterns|Erich Gamma et al.|COMPUTER-SCIENCE|1994",
            "Introduction to Algorithms|Thomas H. Cormen et al.|COMPUTER-SCIENCE|1990",
            "Structure and Interpretation of Computer Programs|Harold Abelson and Gerald Jay Sussman|COMPUTER-SCIENCE|1985",
            "Designing Data-Intensive Applications|Martin Kleppmann|COMPUTER-SCIENCE|2017",
            "Effective Java|Joshua Bloch|COMPUTER-SCIENCE|2001",
            "Refactoring|Martin Fowler|COMPUTER-SCIENCE|1999",
            "Code Complete|Steve McConnell|COMPUTER-SCIENCE|1993",
            "Spring in Action|Craig Walls|COMPUTER-SCIENCE|2005",
            "A Brief History of Time|Stephen Hawking|PHYSICS|1988",
            "Cosmos|Carl Sagan|PHYSICS|1980",
            "The Elegant Universe|Brian Greene|PHYSICS|1999",
            "Surely You're Joking, Mr. Feynman|Richard P. Feynman|PHYSICS|1985",
            "Astrophysics for People in a Hurry|Neil deGrasse Tyson|PHYSICS|2017",
            "Fermat's Enigma|Simon Singh|MATHEMATICS|1997",
            "The Man Who Knew Infinity|Robert Kanigel|MATHEMATICS|1991",
            "Godel, Escher, Bach|Douglas R. Hofstadter|MATHEMATICS|1979",
            "How Not to Be Wrong|Jordan Ellenberg|MATHEMATICS|2014",
            "Zero to One|Peter Thiel|BUSINESS|2014",
            "The Lean Startup|Eric Ries|BUSINESS|2011",
            "Good to Great|Jim Collins|BUSINESS|2001",
            "Start with Why|Simon Sinek|BUSINESS|2009",
            "Shoe Dog|Phil Knight|BUSINESS|2016",
            "The Innovator's Dilemma|Clayton M. Christensen|BUSINESS|1997",
            "Atomic Habits|James Clear|SELF-HELP|2018",
            "The 7 Habits of Highly Effective People|Stephen R. Covey|SELF-HELP|1989",
            "Deep Work|Cal Newport|SELF-HELP|2016",
            "Man's Search for Meaning|Viktor E. Frankl|SELF-HELP|1946",
            "Ikigai|Hector Garcia and Francesc Miralles|SELF-HELP|2016",
            "The Power of Now|Eckhart Tolle|SELF-HELP|1997",
            "Think and Grow Rich|Napoleon Hill|SELF-HELP|1937",
            "The Intelligent Investor|Benjamin Graham|FINANCE|1949",
            "The Psychology of Money|Morgan Housel|FINANCE|2020",
            "A Random Walk Down Wall Street|Burton G. Malkiel|FINANCE|1973",
            "Rich Dad Poor Dad|Robert T. Kiyosaki|FINANCE|1997",
            "Meditations|Marcus Aurelius|PHILOSOPHY|2003",
            "Beyond Good and Evil|Friedrich Nietzsche|PHILOSOPHY|1886",
            "Sophie's World|Jostein Gaarder|PHILOSOPHY|1991",
            "Thus Spoke Zarathustra|Friedrich Nietzsche|PHILOSOPHY|1883",
            "The Art of War|Sun Tzu|PHILOSOPHY|2005",
            "Siddhartha|Hermann Hesse|PHILOSOPHY|1922",
            "Autobiography of a Yogi|Paramahansa Yogananda|SPIRITUALITY|1946",
            "The Bhagavad Gita|Eknath Easwaran|SPIRITUALITY|1985",
            "The Tao of Pooh|Benjamin Hoff|SPIRITUALITY|1982",
            "Be Here Now|Ram Dass|SPIRITUALITY|1971",
            "Charlotte's Web|E. B. White|CHILDRENS|1952",
            "Matilda|Roald Dahl|CHILDRENS|1988",
            "The Little Prince|Antoine de Saint-Exupery|CHILDRENS|1943",
            "Alice's Adventures in Wonderland|Lewis Carroll|CHILDRENS|1865",
            "Where the Wild Things Are|Maurice Sendak|CHILDRENS|1963",
            "The Jungle Book|Rudyard Kipling|CHILDRENS|1894",
            "The Hunger Games|Suzanne Collins|YOUNG-ADULT|2008",
            "The Fault in Our Stars|John Green|YOUNG-ADULT|2012",
            "Divergent|Veronica Roth|YOUNG-ADULT|2011",
            "Percy Jackson: The Lightning Thief|Rick Riordan|YOUNG-ADULT|2005",
            "The Perks of Being a Wallflower|Stephen Chbosky|YOUNG-ADULT|1999",
            "Eragon|Christopher Paolini|YOUNG-ADULT|2002"
    };

    private static final String[] PUBLISHERS = {
            "Penguin Random House India", "HarperCollins India", "Oxford University Press", "Pearson",
            "O'Reilly Media", "Bloomsbury", "Hachette India", "Scribner", "Macmillan", "Westland Books"
    };

    private void seedBooks() {

        int n = 0;

        for (String row : CATALOGUE) {

            String[] p = row.split("\\|");
            Genre genre = genres.get(p[2]);

            Book book = new Book();
            book.setIsbn(isbn13(++n));
            book.setTitle(p[0]);
            book.setAuthor(p[1]);
            book.setGenre(genre);
            book.setPublisher(PUBLISHERS[rnd.nextInt(PUBLISHERS.length)]);
            book.setPublishedDate(LocalDate.of(Integer.parseInt(p[3]), 1 + rnd.nextInt(12), 1 + rnd.nextInt(28)));
            book.setLanguage("English");
            book.setPages(120 + rnd.nextInt(780));
            book.setDescription(p[0] + " by " + p[1] + ". A widely read " + genre.getName()
                    + " title from the library catalogue, popular with members.");
            book.setPrice(BigDecimal.valueOf(199 + rnd.nextInt(1300)).setScale(2));
            book.setCoverImageUrl(COVER_PREFIX + book.getIsbn() + "/300/450");

            int copies = 2 + rnd.nextInt(6);                 // 2..7 copies
            book.setTotalCopies(copies);
            book.setAvailableCopies(copies);

            // A few withdrawn titles so "inactive book" cases exist
            boolean active = !(n % 37 == 0);
            book.setActive(active);

            em.persist(book);
            books.add(new BookState(book, copies));
        }

        em.flush();
    }

    /** Valid ISBN-13 (978 + 9 digits + check digit). Not real ISBNs. */
    private String isbn13(int n) {

        String body = "978" + String.format("%09d", 100_000_000 + n * 37);
        int sum = 0;

        for (int i = 0; i < 12; i++) {
            int digit = body.charAt(i) - '0';
            sum += (i % 2 == 0) ? digit : digit * 3;
        }

        int check = (10 - (sum % 10)) % 10;
        return body + check;
    }

    // =========================================================
    // SUBSCRIPTIONS AND MEMBERSHIP PAYMENTS
    // =========================================================

    private void seedSubscriptions() {

        int activeIndex = 0;

        for (Member m : members) {

            switch (m.kind) {

                case DEMO_MEMBER -> subscribe(m, plan("PREMIUM-365"), 150, true);
                case DEMO_OVERDUE -> subscribe(m, plan("STANDARD-90"), 80, true);
                case DEMO_FINES -> subscribe(m, plan("PREMIUM-365"), 200, true);
                case DEMO_DISABLED -> subscribe(m, plan("STANDARD-90"), 45, true);

                // Still flagged active, but the end date has passed: checkout is refused as "expired"
                case DEMO_EXPIRED -> subscribe(m, plan("BASIC-30"), 36, true);

                case ACTIVE -> {
                    SubscriptionPlan p = randomActivePlan();
                    long maxAgo = Math.max(6, Math.min(p.getDurationDays() - 8, 220));
                    // Members that must hold a loan history need an older subscription
                    long ago = (activeIndex % 9 == 4) ? Math.max(60, maxAgo - 5) : 5 + rnd.nextInt((int) maxAgo);
                    if (activeIndex % 9 == 4 && p.getDurationDays() < 90) {
                        p = plan("STANDARD-90");
                    }
                    subscribe(m, p, ago, true);
                    activeIndex++;
                }

                case EXPIRED_INACTIVE -> {
                    SubscriptionPlan p = plan("STANDARD-90");
                    subscribe(m, p, p.getDurationDays() + 20 + rnd.nextInt(100), false);
                }

                case DEMO_PENDING, PENDING_SUB -> {
                    m.plan = plan("STANDARD-90");
                    m.subscription = buildSubscription(m, m.plan, null, false, PaymentStatus.PENDING);
                    em.persist(m.subscription);
                    membershipPayment(m, PaymentStatus.PENDING, null, null);
                }

                case CANCELLED_SUB -> {
                    m.plan = plan("BASIC-30");
                    m.subscription = buildSubscription(m, m.plan, null, false, PaymentStatus.CANCELLED);
                    em.persist(m.subscription);
                    membershipPayment(m, PaymentStatus.CANCELLED, null, "Payment not completed within 30 minutes");
                }

                case DEMO_NOSUB, NO_SUB -> { /* no subscription on purpose */ }
            }
        }
    }

    private void subscribe(Member m, SubscriptionPlan plan, long startedDaysAgo, boolean active) {

        Instant start = now.minus(Duration.ofDays(startedDaysAgo)).minus(Duration.ofHours(rnd.nextInt(12)));

        m.plan = plan;
        m.subscription = buildSubscription(m, plan, start, active, PaymentStatus.CONFIRMED);
        m.subStart = start;
        m.subEnd = m.subscription.getEndTime();

        em.persist(m.subscription);
        membershipPayment(m, PaymentStatus.CONFIRMED, start, null);
    }

    private Subscription buildSubscription(Member m, SubscriptionPlan plan, Instant start,
                                           boolean active, PaymentStatus paymentStatus) {

        Subscription s = new Subscription();
        s.setUser(m.user);
        s.setPlan(plan);
        s.initializeFromPlan();                     // copies the plan snapshot, resets lifecycle fields
        s.setPaymentStatus(paymentStatus);
        s.setActive(active);
        s.setAutoRenew(false);

        if (start != null) {
            s.setStartTime(start);
            s.setEndTime(start.plus(Duration.ofDays(plan.getDurationDays())));
        }

        return s;
    }

    private void membershipPayment(Member m, PaymentStatus status, Instant start, String failureReason) {

        Payment p = new Payment();
        p.setUser(m.user);
        p.setSubscription(m.subscription);
        p.setPaymentType(PaymentType.MEMBERSHIP);
        p.setPaymentGateway(rnd.nextBoolean() ? PaymentGateways.RAZORPAY : PaymentGateways.STRIPE);
        p.setPaymentStatus(status);
        p.setAmount(m.plan.getPrice());
        p.setCurrency(m.plan.getCurrency());
        p.setDescription("Membership: " + m.plan.getName());
        p.setFailureReason(failureReason);
        p.setInitiatedPaymentAt(start != null ? start.minus(Duration.ofMinutes(4)) : now.minus(Duration.ofMinutes(10)));
        if (status == PaymentStatus.CONFIRMED) {
            p.setCompletedPaymentAt(start);
        }
        fillGatewayIds(p, status == PaymentStatus.CONFIRMED);
        em.persist(p);
    }

    private void fillGatewayIds(Payment p, boolean paid) {

        p.setTransactionId("TXN-SEED-" + String.format("%06d", ++sequence) + "-" + randomToken(6));

        if (p.getPaymentGateway() == PaymentGateways.RAZORPAY) {
            p.setGatewayPaymentLinkId("plink_" + randomToken(14));
            if (paid) p.setGatewayPaymentId("pay_" + randomToken(14));
        } else {
            p.setGatewayPaymentLinkId("cs_test_" + randomToken(24));
            if (paid) p.setGatewayPaymentId("pi_" + randomToken(24));
        }
    }

    private String randomToken(int length) {
        String chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) sb.append(chars.charAt(rnd.nextInt(chars.length())));
        return sb.toString();
    }

    // =========================================================
    // LOAN HISTORY (returned, late, lost, damaged)
    // =========================================================

    private void seedHistory() {

        int activeIndex = 0;

        // Regular active members that get one lost or damaged book in their history
        Map<Integer, Outcome> specials = Map.of(
                2, Outcome.LOST, 7, Outcome.DAMAGED, 11, Outcome.DAMAGED,
                16, Outcome.LOST, 20, Outcome.DAMAGED, 25, Outcome.DAMAGED);

        for (Member m : members) {

            switch (m.kind) {

                case DEMO_MEMBER -> {
                    for (int i = 0; i < 4; i++) createHistoryLoan(m, Outcome.ONTIME, Settle.MIX);
                    createHistoryLoan(m, Outcome.LATE, Settle.MIX);          // settled, so not blocked
                }

                case DEMO_OVERDUE -> {
                    for (int i = 0; i < 3; i++) createHistoryLoan(m, Outcome.ONTIME, Settle.MIX);
                }

                case DEMO_FINES -> {
                    createHistoryLoan(m, Outcome.ONTIME, Settle.MIX);
                    createHistoryLoan(m, Outcome.ONTIME, Settle.MIX);
                    // Pending fines: these block checkout and renewal
                    createHistoryLoan(m, Outcome.LATE, Settle.PENDING);
                    createHistoryLoan(m, Outcome.LATE, Settle.PENDING);
                    createHistoryLoan(m, Outcome.LOST, Settle.PENDING);
                    createHistoryLoan(m, Outcome.DAMAGED, Settle.PARTIAL);   // part-paid at the desk
                }

                case DEMO_EXPIRED, DEMO_DISABLED -> {
                    for (int i = 0; i < 3; i++) createHistoryLoan(m, Outcome.ONTIME, Settle.MIX);
                }

                case EXPIRED_INACTIVE -> {
                    int count = 1 + rnd.nextInt(3);
                    for (int i = 0; i < count; i++) createHistoryLoan(m, randomOutcome(), Settle.MIX);
                }

                case ACTIVE -> {
                    int count = 2 + rnd.nextInt(6);
                    for (int i = 0; i < count; i++) createHistoryLoan(m, randomOutcome(), Settle.MIX);

                    Outcome special = specials.get(activeIndex);
                    if (special != null) createHistoryLoan(m, special, Settle.MIX);

                    activeIndex++;
                }

                default -> { /* nothing for members without a subscription window */ }
            }
        }
    }

    private Outcome randomOutcome() {
        int r = rnd.nextInt(100);
        return r < 78 ? Outcome.ONTIME : Outcome.LATE;
    }

    private int[] durationOptions(SubscriptionPlan plan) {
        int max = plan.getMaxDaysPerBook();
        List<Integer> options = new ArrayList<>();
        for (int d : new int[]{7, 14, 21, 28}) {
            if (d <= max) options.add(d);
        }
        return options.stream().mapToInt(Integer::intValue).toArray();
    }

    private boolean createHistoryLoan(Member m, Outcome outcome, Settle settle) {

        if (!m.hasWindow()) return false;

        Instant histEnd = min(now, m.subEnd).minus(Duration.ofDays(1));
        long windowDays = Duration.between(m.subStart, histEnd).toDays();

        for (int attempt = 0; attempt < 25; attempt++) {

            int[] options = durationOptions(m.plan);
            int base = options[rnd.nextInt(options.length)];
            int renewals = pickRenewals();
            int total = base + RENEWAL_DAYS * renewals;

            // How many days late the book came back (or was reported lost)
            int late = switch (outcome) {
                case ONTIME -> 0;
                case LATE -> 1 + rnd.nextInt(30);
                case LOST -> 2 + rnd.nextInt(18);
                case DAMAGED -> rnd.nextInt(3) == 0 ? 1 + rnd.nextInt(6) : 0;
            };

            long need = (long) total + late + 2;
            if (windowDays < need) continue;

            long offset = rnd.nextInt((int) (windowDays - need + 1));
            Instant checkout = m.subStart.plus(Duration.ofDays(offset)).plus(Duration.ofHours(8 + rnd.nextInt(9)));
            Instant due = checkout.plus(Duration.ofDays(total));

            BookState bs = pickBook(outcome == Outcome.LOST || outcome == Outcome.DAMAGED);
            if (bs == null) continue;

            Instant closeTime = (late == 0)
                    ? checkout.plus(Duration.ofDays(1 + rnd.nextInt(Math.max(1, total - 1)))).plus(Duration.ofHours(rnd.nextInt(6)))
                    : due.plus(Duration.ofDays(late - 1)).plus(Duration.ofHours(1 + rnd.nextInt(20)));

            if (closeTime.isAfter(histEnd.plus(Duration.ofHours(23)))) continue;

            BookLoan loan = baseLoan(m.user, bs.book, checkout, total, renewals);
            List<Fine> fines = new ArrayList<>();

            switch (outcome) {

                case ONTIME, LATE -> {
                    loan.setStatus(BookLoanStatus.RETURNED);
                    loan.setActualReturnDate(closeTime);
                    addOverdueFine(fines, loan, due, closeTime);
                }

                case DAMAGED -> {
                    loan.setStatus(BookLoanStatus.DAMAGED);
                    loan.setActualReturnDate(closeTime);
                    loan.setCopyWrittenOff(true);
                    loan.setNotes("[Return] " + pick("Water damage on the cover and first pages",
                            "Torn pages and a broken spine", "Heavy highlighting and missing pages"));
                    bs.total--;
                    bs.available--;
                    addOverdueFine(fines, loan, due, closeTime);
                    fines.add(newFine(loan, FineType.DAMAGE,
                            BigDecimal.valueOf(100 + 10L * rnd.nextInt(30)).setScale(2), "Book returned damaged"));
                }

                case LOST -> {
                    loan.setStatus(BookLoanStatus.LOST);
                    loan.setCopyWrittenOff(true);
                    loan.setNotes("[Lost] " + pick("Member reported the book stolen", "Left on a train",
                            "Could not be found after a home move"));
                    bs.total--;
                    bs.available--;
                    addOverdueFine(fines, loan, due, closeTime);
                    fines.add(newFine(loan, FineType.LOST, bs.book.getPrice().setScale(2), "Book reported lost"));
                }
            }

            em.persist(loan);

            Instant settleAt = min(now, closeTime.plus(Duration.ofHours(2 + rnd.nextInt(46))));
            for (Fine fine : fines) {
                applySettlement(fine, settle, settleAt);
            }

            return true;
        }

        return false;
    }

    private int pickRenewals() {
        int r = rnd.nextInt(100);
        if (r < 70) return 0;
        if (r < 90) return 1;
        return MAX_RENEWALS;
    }

    private BookLoan baseLoan(Users user, Book book, Instant checkout, int totalDays, int renewals) {

        BookLoan loan = new BookLoan();
        loan.setUser(user);
        loan.setBook(book);
        loan.setType(BookLoanType.CHECKOUT);          // the app leaves this at CHECKOUT, so the seed does too
        loan.setStatus(BookLoanStatus.CHECKED_OUT);
        loan.setCheckoutDate(checkout);
        loan.setLoanDurationDays(totalDays);
        loan.setDueDate(checkout.plus(Duration.ofDays(totalDays)));   // must equal checkout + duration
        loan.setRenewalCount(renewals);
        loan.setMaxRenewalCount(MAX_RENEWALS);
        return loan;
    }

    private void addOverdueFine(List<Fine> fines, BookLoan loan, Instant due, Instant until) {

        long days = lateDays(due, until);
        if (days == 0) return;

        BigDecimal uncapped = FINE_PER_DAY.multiply(BigDecimal.valueOf(days));
        BigDecimal amount = uncapped.min(MAX_OVERDUE_FINE).setScale(2, RoundingMode.HALF_UP);

        String reason = "Returned/reported " + days + " day(s) late"
                + (uncapped.compareTo(MAX_OVERDUE_FINE) > 0 ? " (fine capped)" : "");

        fines.add(newFine(loan, FineType.OVERDUE, amount, reason));
    }

    private long lateDays(Instant due, Instant until) {
        if (!until.isAfter(due)) return 0;
        long seconds = Duration.between(due, until).getSeconds();
        return (seconds + 86_399) / 86_400;
    }

    // =========================================================
    // FINES AND SETTLEMENT
    // =========================================================

    private Fine newFine(BookLoan loan, FineType type, BigDecimal amount, String reason) {

        Fine fine = new Fine();
        fine.setUser(loan.getUser());
        fine.setBookLoan(loan);
        fine.setType(type);
        fine.setAmount(amount);
        fine.setStatus(FineStatus.PENDING);
        fine.setReason(reason);
        return fine;
    }

    private void applySettlement(Fine fine, Settle settle, Instant settleAt) {

        switch (settle) {

            case PENDING -> em.persist(fine);

            case PARTIAL -> {
                if (fine.getType() != FineType.DAMAGE) {
                    em.persist(fine);
                    return;
                }
                BigDecimal part = fine.getAmount().multiply(new BigDecimal("0.40")).setScale(2, RoundingMode.HALF_UP);
                fine.setPaidAmount(part);                       // still PENDING: part paid
                em.persist(fine);

                FinePayment fp = new FinePayment(fine, null, FineSettlementSource.ADMIN_DESK, part);
                fp.setAppliedAmount(part);
                em.persist(fp);
            }

            case MIX -> {
                int r = rnd.nextInt(100);
                if (r < 50) settleAtDesk(fine, settleAt);
                else if (r < 80) settleOnline(fine, settleAt);
                else waive(fine, settleAt);
            }
        }
    }

    private void settleAtDesk(Fine fine, Instant at) {

        fine.setStatus(FineStatus.PAID);
        fine.setSettledDate(at);
        fine.setSettlementSource(FineSettlementSource.ADMIN_DESK);
        fine.setSettledBy(admin);
        fine.setPaidAmount(fine.getAmount());
        em.persist(fine);

        FinePayment fp = new FinePayment(fine, null, FineSettlementSource.ADMIN_DESK, fine.getAmount());
        fp.setAppliedAmount(fine.getAmount());
        em.persist(fp);

        deskBundles.add(new FineBundle(fine, fp, null));
    }

    private void settleOnline(Fine fine, Instant at) {

        Payment payment = new Payment();
        payment.setUser(fine.getUser());
        payment.setSubscription(null);
        payment.setPaymentType(PaymentType.FINE);
        payment.setPaymentGateway(rnd.nextBoolean() ? PaymentGateways.RAZORPAY : PaymentGateways.STRIPE);
        payment.setPaymentStatus(PaymentStatus.CONFIRMED);
        payment.setAmount(fine.getAmount());
        payment.setCurrency("INR");
        payment.setDescription("Library fine payment (1 fine(s))");
        payment.setInitiatedPaymentAt(at.minus(Duration.ofMinutes(8)));
        payment.setCompletedPaymentAt(at);
        fillGatewayIds(payment, true);
        em.persist(payment);

        fine.setStatus(FineStatus.PAID);
        fine.setSettledDate(at);
        fine.setSettlementSource(FineSettlementSource.ONLINE_PAYMENT);
        fine.setPaidAmount(fine.getAmount());
        fine.setPayment(payment);
        em.persist(fine);

        FinePayment fp = new FinePayment(fine, payment, FineSettlementSource.ONLINE_PAYMENT, fine.getAmount());
        fp.setAppliedAmount(fine.getAmount());
        em.persist(fp);

        onlineBundles.add(new FineBundle(fine, fp, payment));
    }

    private void waive(Fine fine, Instant at) {

        fine.setStatus(FineStatus.WAIVED);
        fine.setSettledDate(at);
        fine.setSettlementSource(FineSettlementSource.ADMIN_WAIVER);
        fine.setSettledBy(admin);
        fine.setWaiverReason(pick("Medical emergency", "Book was already worn at checkout",
                "First offence, goodwill gesture", "Library system downtime"));
        em.persist(fine);
    }

    // =========================================================
    // ACTIVE LOANS (current, overdue)
    // =========================================================

    private void seedActiveLoans() {

        int activeIndex = 0;

        for (Member m : members) {

            switch (m.kind) {

                case DEMO_MEMBER -> createActiveLoans(m, 2, false);          // 2 of 8 slots used, on time

                case DEMO_OVERDUE -> createActiveLoans(m, 2, true);          // two overdue books

                case DEMO_DISABLED -> createActiveLoans(m, 1, false);

                case ACTIVE -> {
                    boolean overdueMember = activeIndex == 4 || activeIndex == 13 || activeIndex == 22;

                    if (overdueMember) {
                        createActiveLoans(m, 1, true);
                    } else {
                        int cap = Math.min(m.plan.getMaxBooksAllowed(), 3);
                        createActiveLoans(m, rnd.nextInt(cap + 1), false);
                    }
                    activeIndex++;
                }

                default -> { /* no active loans */ }
            }
        }
    }

    private void createActiveLoans(Member m, int count, boolean overdue) {

        for (int i = 0; i < count; i++) {

            if (m.activeCount >= m.plan.getMaxBooksAllowed()) return;

            BookState bs = pickAvailableBook(m);
            if (bs == null) return;

            int[] options = durationOptions(m.plan);
            int base = options[rnd.nextInt(options.length)];

            Instant checkout;
            int renewals;
            int total;

            if (overdue) {
                renewals = 0;
                total = base;
                int daysLate = 3 + rnd.nextInt(23);
                checkout = now.minus(Duration.ofDays((long) total + daysLate)).minus(Duration.ofHours(rnd.nextInt(10)));
            } else {
                renewals = rnd.nextInt(100) < 30 ? 1 + rnd.nextInt(MAX_RENEWALS) : 0;
                total = base + RENEWAL_DAYS * renewals;

                long sinceStart = Duration.between(m.subStart, now).toDays();
                long elapsed = Math.min(1 + rnd.nextInt(Math.max(1, total - 3)), sinceStart - 1);
                if (elapsed < 1) return;

                checkout = now.minus(Duration.ofDays(elapsed)).minus(Duration.ofHours(rnd.nextInt(10)));
            }

            BookLoan loan = baseLoan(m.user, bs.book, checkout, total, renewals);
            loan.setStatus(BookLoanStatus.CHECKED_OUT);
            em.persist(loan);

            bs.available--;
            m.activeCount++;
            m.activeBookIds.add(bs.book.getId());
        }
    }

    // =========================================================
    // REFUNDS (keeps Payment, Fine and FinePayment counters in step)
    // =========================================================

    private void seedRefunds() {

        if (onlineBundles.size() >= 3) {
            refund(onlineBundles.get(0), "0.50", RefundMethod.GATEWAY, RefundStatus.COMPLETED,
                    "Charged twice by mistake, half returned", "rfnd_seed_" + randomToken(10), null);

            refund(onlineBundles.get(1), "1.00", RefundMethod.GATEWAY, RefundStatus.FAILED,
                    "Fine reversed after the book was found", null,
                    "Gateway timeout while creating the refund");

            refund(onlineBundles.get(2), "0.50", RefundMethod.GATEWAY, RefundStatus.PROCESSING,
                    "Partial goodwill refund", "rfnd_seed_" + randomToken(10), null);
        }

        if (!deskBundles.isEmpty()) {
            refund(deskBundles.get(0), "1.00", RefundMethod.DESK, RefundStatus.COMPLETED,
                    "Cash handed back at the desk", null, null);
        }
    }

    private void refund(FineBundle b, String fraction, RefundMethod method, RefundStatus status,
                        String reason, String gatewayRefundId, String failureReason) {

        BigDecimal amount = b.fine.getAmount().multiply(new BigDecimal(fraction)).setScale(2, RoundingMode.HALF_UP);

        PaymentRefund r = new PaymentRefund();
        r.setUser(b.fine.getUser());
        r.setPayment(b.payment);
        r.setFine(b.fine);
        r.setAmount(amount);
        r.setMethod(method);
        r.setStatus(status);
        r.setReason(reason);
        r.setGatewayRefundId(gatewayRefundId);
        r.setFailureReason(failureReason);
        if (status == RefundStatus.COMPLETED) {
            r.setCompletedAt(now.minus(Duration.ofHours(6 + rnd.nextInt(48))));
        }
        em.persist(r);

        // Refunds asked for count against the totals, whether or not the gateway has sent them yet
        b.fine.setRefundedAmount(b.fine.getRefundedAmount().add(amount));
        b.finePayment.setRefundedAmount(b.finePayment.getRefundedAmount().add(amount));
        if (b.payment != null) {
            b.payment.setRefundedAmount(b.payment.getRefundedAmount().add(amount));
        }
    }

    // =========================================================
    // STOCK AND BOOK PICKING
    // =========================================================

    /** Write the final copy counts: total_copies and available_copies stay consistent. */
    private void syncBookStock() {
        for (BookState bs : books) {
            bs.book.setTotalCopies(bs.total);
            bs.book.setAvailableCopies(bs.available);
        }
    }

    private BookState pickBook(boolean needSpareCopy) {
        for (int i = 0; i < 300; i++) {
            BookState bs = books.get(rnd.nextInt(books.size()));
            if (!Boolean.TRUE.equals(bs.book.getActive())) continue;
            if (needSpareCopy && bs.available < 2) continue;
            return bs;
        }
        return null;
    }

    private BookState pickAvailableBook(Member m) {
        for (int i = 0; i < 300; i++) {
            BookState bs = books.get(rnd.nextInt(books.size()));
            if (!Boolean.TRUE.equals(bs.book.getActive())) continue;
            if (bs.available <= 0) continue;
            if (m.activeBookIds.contains(bs.book.getId())) continue;
            return bs;
        }
        return null;
    }

    // =========================================================
    // HELPERS
    // =========================================================

    private String pick(String... options) {
        return options[rnd.nextInt(options.length)];
    }

    private static Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }

    // =========================================================
    // RESET (removes only rows created by this seeder)
    // =========================================================

    private void resetSeedData() {

        String pattern = "%" + SEED_DOMAIN;
        String seedUsers = "select u.id from Users u where u.email like :p";

        delete("delete from PaymentRefund r where r.user.id in (" + seedUsers + ")", pattern);
        delete("delete from FinePayment fp where fp.fine.id in "
                + "(select f.id from Fine f where f.user.id in (" + seedUsers + "))", pattern);
        delete("delete from Fine f where f.user.id in (" + seedUsers + ")", pattern);
        delete("delete from BookLoan l where l.user.id in (" + seedUsers + ")", pattern);
        delete("delete from Payment p where p.user.id in (" + seedUsers + ")", pattern);
        delete("delete from Subscription s where s.user.id in (" + seedUsers + ")", pattern);
        delete("delete from RefreshToken t where t.user.id in (" + seedUsers + ")", pattern);
        delete("delete from UserAuthProvider a where a.user.id in (" + seedUsers + ")", pattern);
        delete("delete from Users u where u.email like :p", pattern);

        // Catalogue rows are recognised by their cover URL and codes
        em.createQuery("delete from Book b where b.coverImageUrl like :p")
                .setParameter("p", COVER_PREFIX + "%")
                .executeUpdate();

        List<String> childCodes = new ArrayList<>();
        List<String> parentCodes = new ArrayList<>();
        for (String code : List.of("LITERARY", "CLASSICS", "HISTORICAL-FICTION", "CRIME", "THRILLER",
                "SCIENCE-FICTION", "FANTASY", "BIOGRAPHY", "HISTORY", "ESSAYS", "COMPUTER-SCIENCE",
                "PHYSICS", "MATHEMATICS", "BUSINESS", "SELF-HELP", "FINANCE", "PHILOSOPHY",
                "SPIRITUALITY", "CHILDRENS", "YOUNG-ADULT")) {
            childCodes.add(code);
        }
        for (String code : List.of("FICTION", "MYSTERY", "SCIFI-FANTASY", "NON-FICTION", "SCIENCE-TECH",
                "BUSINESS-LIFE", "PHILOSOPHY-FAITH", "KIDS-YA")) {
            parentCodes.add(code);
        }

        em.createQuery("delete from Genre g where g.code in :codes")
                .setParameter("codes", childCodes)
                .executeUpdate();
        em.createQuery("delete from Genre g where g.code in :codes")
                .setParameter("codes", parentCodes)
                .executeUpdate();

        em.createQuery("delete from SubscriptionPlan sp where sp.planCode in :codes")
                .setParameter("codes", List.of("BASIC-30", "STANDARD-90", "PREMIUM-365", "STUDENT-180", "LEGACY-30"))
                .executeUpdate();

        em.flush();
        em.clear();
    }

    private void delete(String jpql, String pattern) {
        em.createQuery(jpql).setParameter("p", pattern).executeUpdate();
    }
}