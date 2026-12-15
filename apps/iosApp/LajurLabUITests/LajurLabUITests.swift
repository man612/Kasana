import XCTest

final class LajurLabUITests: XCTestCase {
    @MainActor
    func testSharedEntry() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))

        func element(_ tag: String) -> XCUIElement {
            let node = app.descendants(matching: .any).matching(identifier: tag).firstMatch
            XCTAssertTrue(node.waitForExistence(timeout: 10), "Missing semantics: " + tag)
            return node
        }
        func record(_ name: String) {
            let image = XCTAttachment(screenshot: app.screenshot())
            image.name = name
            image.lifetime = .keepAlways
            add(image)
        }
        func awaitValue(_ condition: String, on node: XCUIElement) {
            let match = XCTNSPredicateExpectation(predicate: NSPredicate(format: condition), object: node)
            XCTAssertEqual(XCTWaiter.wait(for: [match], timeout: 10), .completed, condition)
        }

        let balance = element("trial-balance")
        XCTAssertEqual(balance.label, "Rp1.250.000")
        let apply = element("trial-apply")
        XCTAssertFalse(apply.isEnabled)
        record("lajur-shared-before")

        let amount = element("trial-amount")
        amount.tap()
        amount.typeText("12500")
        awaitValue("isEnabled == true", on: apply)
        XCTAssertEqual(balance.label, "Rp1.250.000")
        apply.tap()
        awaitValue("label == 'Rp1.237.500'", on: balance)
        XCTAssertEqual(element("trial-applied").label, "Tercatat di simulasi")
        XCTAssertFalse(apply.isEnabled)
        record("lajur-shared-after")
    }
}
