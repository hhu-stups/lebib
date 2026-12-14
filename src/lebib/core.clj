(ns lebib.core
  (:gen-class)
  (:require
            [clojure.string :as string]
            [clojure.tools.cli :refer  [parse-opts]]
            [clojure.java.io :as io]
            [hiccup.core :as h :refer [html]]
            [hiccup.page :refer [html5]]
            [hiccup.util :refer [escape-html]]
            [lebib.filters :refer [filtered]]
            [lebib.maps :refer [authors]]
            [lebib.www3-hhu.pdf :refer [has-pdf? get-url]])
  (:import [org.jbibtex BibTeXParser
                        LaTeXParser
                        LaTeXPrinter]))


(def parser (proxy [BibTeXParser][]
              (checkStringResolution [k t] (println :unresolved-string k t))
              (checkCrossReferenceResolution [k t] (println :unresolved-reference k t))))

(def latex-parser (LaTeXParser.))

(def latex-printer (LaTeXPrinter.))

(defn de-latex [str]
  (if-not (nil? (some #{\{} str))
    (.print latex-printer (.parse latex-parser str))
    str))


(def order {:inproceedings [:booktitle :editor :series :volume :number :publisher]
            :proceedings [:editor :series :volume :number :publisher]
            :incollection [:booktitle :editor :series :volume :number :publisher]
            :article [:journal :journaltitle :volume :number :publisher]
            :book [:publisher]
            :mastersthesis [:school :institution]
            :mathesis [:school :institution]
            :phdthesis [:school :institution]
            :thesis [:school :institution]
            :report [:institution :number]
            :techreport [:institution :number]})

; Label shown in the small type badge above each title.
(def type-label {:article       "Journal"
                 :inproceedings "Conference"
                 :incollection  "Book Chapter"
                 :proceedings   "Proceedings"
                 :book          "Book"
                 :mastersthesis "Master Thesis"
                 :mathesis      "Master Thesis"
                 :phdthesis     "PhD Thesis"
                 :thesis        "Thesis"
                 :report        "Report"
                 :techreport    "Technical Report"
                 :unpublished   "Unpublished"
                 :misc          "Misc"})

(def in-prefix? #{:inproceedings :incollection})

; Contributions to workshops/seminars are published as @inproceedings, too.
; Tell them apart by their booktitle; `stupstype = {...}` in the .bib file
; overrides the detected label.
(defn entry-label [{:keys [type booktitle stupstype]}]
  (let [bt (string/lower-case (str booktitle))]
    (cond
      (not (string/blank? stupstype)) (string/trim stupstype)
      (and (in-prefix? type) (re-find #"workshop|\bws\b" bt)) "Workshop"
      (and (in-prefix? type) (re-find #"seminar" bt)) "Seminar"
      :else (type-label type))))

; Only contributions to a larger work are prefixed with "In"; the type of all
; other entries is already shown by the badge.
(defn- esc [s] (when s (escape-html (str s))))

(def ^:private page-count-types #{:book :phdthesis :mastersthesis :mathesis :thesis})

; Page information in one consistent form, whatever the .bib file uses:
; "122--137", "122-137", "pp. 122 - 137" -> "pp. 122\u2013137"; "58" -> "p. 58";
; "94--" -> "pp. 94 ff."; "36 p" (or a single number for a thesis/book) -> "36 pages".
(defn format-pages [type v]
  (let [v (-> (str v) string/trim (string/replace #"(?i)^(pp?\.|pages?|S\.)\s*" ""))]
    (if-let [[_ n] (re-matches #"(?i)(\d+)\s*(p|pp|pages?|S|Seiten)\.?" v)]
      (str n " pages")
      (if-let [[_ from to] (re-matches #"([^\s\u2013\u2014-]+)\s*(?:-+|\u2013|\u2014)\s*([^\s\u2013\u2014-]*)" v)]
        (cond
          (string/blank? to) (str "pp. " from " ff.")
          (= from to) (str "p. " from)
          :else (str "pp. " from "\u2013" to))
        (cond
          (string/blank? v) nil
          (and (page-count-types type) (re-matches #"\d+" v)) (str v " pages")
          (re-matches #"[\w:.]+" v) (str "p. " v)
          :else v)))))

(defn publication [{:keys [type] :as entry}]
  ; NOTE: since biber 2.6 (see Makefile) year and month fields are normalized into a date field
  ; TODO: properly format year and month in the date entry, if available
  (let [field (fn [k] (let [v (string/trim (str (get entry k)))]
                             (when-not (string/blank? v) v)))
        pages (some->> (or (field :pages) (field :page)) (format-pages type))
        fields (concat (keep field (get order type))
                       [pages]
                       (keep field [:date :year]))
        pub (string/join ", " (remove nil? fields))]
    (if (in-prefix? type)
      (str "In " pub)
      pub)))

(defn- strip-period [s]
  (string/replace (string/trim (str s)) #"\.$" ""))

(defn- doi-link [{:keys [doiurl doi]}]
  (cond
    (not (string/blank? doiurl)) doiurl
    (not (string/blank? doi)) (str "https://doi.org/"
                                   (-> doi (string/replace "\\" "") string/trim
                                       (string/replace #"^(https?://(dx\.)?doi\.org/)" "")))))

(defn- icon [path]
  [:svg {:viewBox "0 0 16 16" :aria-hidden "true" :focusable "false"}
   [:path {:fill "currentColor" :d path}]])

(def ^:private icon-pdf  "M4 1h5l4 4v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V2a1 1 0 0 1 1-1zm4.5 1.5V6H12zM5 9v1h6V9zm0 2v1h6v-1z")
(def ^:private icon-link "M9 2h5v5h-1.5V4.6L7.3 9.8 6.2 8.7l5.2-5.2H9zM3 4h4v1.5H4.5v6h6V9H12v4H3z")

(defn- button [href label title & [primary? icon-path]]
  [:a {:class (str "lebib-btn" (when primary? " lebib-btn-primary"))
       :href (esc href) :title (esc title)
       :target "_blank" :rel "noopener"}
   (when icon-path (icon icon-path))
   label])

(defn render-author [name]
  (if-let [url (get authors name)]
    (html [:a {:href (esc url) :title (esc name)} (esc name)])
    (esc name)))

(defn render-entry [{:keys [citekey title author url doiurl abstract type] :as e}]
  (let [pdf?  (has-pdf? (str citekey ".pdf"))
        doi   (doi-link e)
        title' (strip-period title)]
    (html
      [:li {:class "lebib-entry" :id (esc citekey)}
       (when-let [label (entry-label e)]
         [:span.lebib-type label])
       [:div.lebib-title (esc title')]
       (when (seq author)
         [:div.lebib-authors (string/join ", " (map render-author author))])
       (let [venue (publication e)]
         (when-not (string/blank? venue)
           [:div.lebib-venue (esc venue)]))
       (when (or pdf? doi url (not (string/blank? abstract)))
         [:div.lebib-actions
          (when pdf? (button (get-url (str citekey ".pdf")) "PDF" title' true icon-pdf))
          (when doi (button doi "DOI" title' false icon-link))
          (when-not (string/blank? url) (button url "Link" title' false icon-link))
          (when-not (string/blank? abstract)
            [:details.lebib-abstract
             [:summary "Abstract"]
             [:div.lebib-abstract-text (esc abstract)]])])
       (when-not (string/blank? doiurl)
         [:div.lebib-notice "The final authenticated version is available online at "
          [:a {:href (esc doiurl) :title (esc title')} (esc doiurl)] "."])])))

(defn parse [filename]
  (with-open [rdr (clojure.java.io/reader filename)]
    (.parse parser rdr)
    #_(let [parser (BibTeXParser.)]
      )))

(defn as-clj [[k v]]
  (let [k (keyword (string/lower-case (.getValue k)))
        v' (.toUserString v)] [k v']))

(defmulti translate (fn [[k v]] k))
(defmethod translate :type [[k v]] [k (-> v string/lower-case keyword)])
(defmethod translate :year [[k v]] [k (read-string v)])
(defmethod translate :author [[k v]] [k (map #(-> % de-latex .trim) (string/split v #" and "))])
(defmethod translate :stupskeywords [[k v]] [k (map keyword (string/split (string/lower-case v) #","))])
(defmethod translate :default [[k v]] [k (de-latex v)])


(defn entry->clj [key entry]
  (into {:citekey key
         :type (keyword (string/lower-case (.. entry getType getValue)))}
        (map (comp translate as-clj) (.getFields entry))))

(defn bib->clj [db]
  (->> db
       (.getEntries)
       (map (fn [[key entry]] (entry->clj (.getValue key) entry)))))


(def css (slurp (io/resource "lebib.css")))

(defn- count-label [n]
  (str n (if (= 1 n) " publication" " publications")))

(defn render-section [[year entries]]
  (html [:section {:class "lebib-year" :id (str year)}
         [:h3.lebib-year-title year [:span.lebib-count (count-label (count entries))]]
         [:ul.lebib-list.list-unstyled (map render-entry entries)]]))

(defn render-toc [entries]
  (when (< 1 (count entries))
    (html [:nav {:class "lebib-years" :aria-label "Publications by year"}
           (map
             (fn [[year es]] [:a {:href (str "#" year) :title (count-label (count es))} year])
             entries)])))

(defn- render-body [showtoc entries]
  [:div.lebib
   [:style css]
   (when showtoc (render-toc entries))
   (map render-section entries)])

(defn- render-page [showtoc entries]
  (html5 {:lang "en"}
   [:head
    [:meta {:charset "utf-8"}]
    [:meta {:name "viewport" :content "width=device-width, initial-scale=1"}]
    [:title "Publications"]
    [:style "body{margin:0 auto;max-width:60rem;padding:2rem 1rem;font-family:system-ui,-apple-system,\"Segoe UI\",Roboto,sans-serif}"]]
   [:body (render-body showtoc entries)]))

; The web server delivers the files as text/html without a charset, so
; browsers and TYPO3 may read UTF-8 as Windows-1252 (an en dash shows up as three odd characters).
; Writing every non-ASCII character as a numeric character reference makes the
; output independent of the charset.
(defn ascii-html [s]
  (let [sb (StringBuilder.)]
    (doseq [cp (iterator-seq (.iterator (.codePoints ^String s)))]
      (if (< cp 128)
        (.appendCodePoint sb (int cp))
        (.append sb (str "&#" cp ";"))))
    (str sb)))

(defn- render-snippet [showtoc entries]
  (html (render-body showtoc entries)))

(defn- to-filename [key] (string/replace (-> key name string/lower-case) #"[^a-z0-9]" "_"))

(defn- save [output-format showtoc dir key db]
  (let [f (output-format {:full render-page :snippet render-snippet})]
    (spit (str dir (to-filename key) ".html") (ascii-html (f showtoc db)) :encoding "UTF-8")))

(defn- sort-by-year [db]
  (into
    (sorted-map-by (fn [k1 k2] (let [y1 (:year (db k1))
                                     y2 (:year (db k2))]
                                 (* -1 (compare [y1 k1] [y2 k2])))))
        db))

(def cli-options
  ;; An option with a required argument
  [["-m" "--mode MODE" "Output mode: 'full' for HTML Document or 'snippet' for a fragment."
    :default :snippet
    :parse-fn keyword
    :validate [#(some #{%} [:full :snippet]) "Must be either 'full' or 'snippet'"]]
   ["-nt" "--no-toc" "Disable table of contents generation."
                   :default true
                   :id :showtoc
                   :parse-fn not]
   ["-h" "--help"]])


(defn print-usage
  ([summary] (print-usage summary nil))
  ([summary error]
   (when-not (nil? error)
     (println error \newline \newline))
   (println (string/join
     \newline
     ["LeBib bibtex to html transformer."
      ""
      "Usage: lebib [options] bib-file output-dir"
      ""
      "Options:"
      summary]))))

(defn render [bibfile mode showtoc output-dir]
  (let [db (bib->clj (parse bibfile))
        ff (filtered db)
        grouped-by-year (map (fn [[filter-name entries]]
                               [filter-name (into (sorted-map-by >) (group-by :year entries))]) ff)]
    (doseq [[filter-name entries] grouped-by-year]
      (save mode showtoc output-dir filter-name entries))
    (spit (str output-dir "lebib.css") css :encoding "UTF-8")))

(defn -main [& args]
  ; XXX validate cli input
  (let [opts (parse-opts args cli-options)
        {:keys [options arguments summary errors]} opts
        mode       (:mode options)
        help       (:help options)
        showtoc    (:showtoc options)
        bibfile    (first arguments)
        output-dir (last arguments)]
    (cond
      (not (nil? errors)) (print-usage summary (string/join "\n" errors))
      (true? help) (print-usage summary)
      (nil? bibfile) (print-usage summary ".bib file is required.")
      (nil? output-dir) (print-usage summary "Output directory for generate bib file is required.")
      :otherwise (render bibfile mode showtoc output-dir))))
